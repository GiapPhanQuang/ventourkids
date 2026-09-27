package com.ventourkids.features.analytics.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.analytics.dto.AnalyticsOverviewResponse;
import com.ventourkids.features.analytics.dto.FeedbackAnalyticsResponse;
import com.ventourkids.features.analytics.dto.MonthlyRevenueResponse;
import com.ventourkids.features.analytics.dto.RevenueDrilldownResponse;
import com.ventourkids.features.analytics.dto.TourManagerDailyOpsResponse;
import com.ventourkids.features.analytics.dto.TourPackageStatsResponse;
import com.ventourkids.features.analytics.dto.TourStatusAnalyticsResponse;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.Contract;
import com.ventourkids.features.booking.entity.ContractStatus;
import com.ventourkids.features.booking.entity.TourCancellation;
import com.ventourkids.features.booking.entity.TourCancellationStatus;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.ContractRepository;
import com.ventourkids.features.booking.repository.TourCancellationRepository;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.tourclosing.entity.TourClosingChecklist;
import com.ventourkids.features.tourclosing.entity.TourClosingStatus;
import com.ventourkids.features.tourclosing.repository.TourClosingChecklistRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {

    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ContractRepository contractRepository;
    private final BookingRepository bookingRepository;
    private final TourCancellationRepository tourCancellationRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final TourPackageRepository tourPackageRepository;
    private final TourClosingChecklistRepository checklistRepository;
    private final IncidentReportRepository incidentReportRepository;
    private final SchoolRepository schoolRepository;

    public AnalyticsService(
            ContractRepository contractRepository,
            BookingRepository bookingRepository,
            TourCancellationRepository tourCancellationRepository,
            OperationPlanRepository operationPlanRepository,
            TourPackageRepository tourPackageRepository,
            TourClosingChecklistRepository checklistRepository,
            IncidentReportRepository incidentReportRepository,
            SchoolRepository schoolRepository) {
        this.contractRepository = contractRepository;
        this.bookingRepository = bookingRepository;
        this.tourCancellationRepository = tourCancellationRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.tourPackageRepository = tourPackageRepository;
        this.checklistRepository = checklistRepository;
        this.incidentReportRepository = incidentReportRepository;
        this.schoolRepository = schoolRepository;
    }

    @Transactional(readOnly = true)
    public AnalyticsOverviewResponse overview(LocalDate from, LocalDate to, AnalyticsScope scope) {
        DateRange range = resolveRange(from, to);
        CancellationIncomeAgg cancelIncome = cancellationIncomeInRange(range, scope);
        BookingConversion conversion = bookingConversion(range, scope);
        if (scope.isSales()) {
            List<Contract> contracts = recognizedContractsInRange(range, scope);
            BigDecimal revenue = sumConfirmedAmount(contracts);
            // Sales: cancelled HĐ are excluded from doanh số; cancellationIncome is retained cash only.
            return new AnalyticsOverviewResponse(
                    revenue,
                    contracts.size(),
                    conversion.eligible(),
                    null,
                    0,
                    "VND",
                    cancelIncome.amount(),
                    cancelIncome.count(),
                    conversion.eligible(),
                    conversion.converted());
        }

        // Tour Manager: same as Sales — cancelled HĐ are excluded from doanh thu;
        // cancellationIncome is retained cash only (paid − refund).
        List<Contract> contracts = recognizedContractsInRange(range, scope);
        BigDecimal revenue = sumConfirmedAmount(contracts);
        FeedbackAgg feedback = aggregateFeedback(range, null, scope);
        return new AnalyticsOverviewResponse(
                revenue,
                contracts.size(),
                operationPlansInRange(range).size(),
                feedback.average(),
                feedback.count(),
                "VND",
                cancelIncome.amount(),
                cancelIncome.count(),
                conversion.eligible(),
                conversion.converted());
    }

    @Transactional(readOnly = true)
    public MonthlyRevenueResponse monthlyRevenue(int year, AnalyticsScope scope) {
        int safeYear = year > 0 ? year : LocalDate.now(VN_ZONE).getYear();
        Map<Integer, BigDecimal> revenueByMonth = new HashMap<>();
        Map<Integer, Long> countByMonth = new HashMap<>();
        for (int m = 1; m <= 12; m++) {
            revenueByMonth.put(m, BigDecimal.ZERO);
            countByMonth.put(m, 0L);
        }
        Map<UUID, LocalDate> plannedByBooking = scope.isTourManager() ? plannedDateByBookingId() : Map.of();

        for (Contract contract : allRecognizedContracts(scope)) {
            if (contract.getConfirmedTotalAmount() == null) {
                continue;
            }
            LocalDate bucket = revenueBucketDate(contract, scope, plannedByBooking);
            if (bucket == null || bucket.getYear() != safeYear) {
                continue;
            }
            int month = bucket.getMonthValue();
            revenueByMonth.merge(month, contract.getConfirmedTotalAmount(), BigDecimal::add);
            countByMonth.merge(month, 1L, Long::sum);
        }

        List<MonthlyRevenueResponse.MonthlyRevenuePoint> months = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            months.add(new MonthlyRevenueResponse.MonthlyRevenuePoint(
                    m, revenueByMonth.get(m), countByMonth.get(m)));
        }
        return new MonthlyRevenueResponse(safeYear, "VND", months);
    }

    @Transactional(readOnly = true)
    public RevenueDrilldownResponse revenueDrilldown(int year, int month, AnalyticsScope scope) {
        int safeYear = year > 0 ? year : LocalDate.now(VN_ZONE).getYear();
        int safeMonth = Math.min(12, Math.max(1, month));
        Map<UUID, String> packageNames = packageNameMap();
        Map<UUID, LocalDate> plannedByBooking = scope.isTourManager() ? plannedDateByBookingId() : Map.of();

        List<RevenueDrilldownResponse.RevenueDrilldownItem> items = new ArrayList<>();
        for (Contract contract : allRecognizedContracts(scope)) {
            if (contract.getConfirmedTotalAmount() == null) {
                continue;
            }
            LocalDate bucket = revenueBucketDate(contract, scope, plannedByBooking);
            if (bucket == null || bucket.getYear() != safeYear || bucket.getMonthValue() != safeMonth) {
                continue;
            }
            Booking booking = bookingOf(contract);
            UUID packageId = booking != null ? booking.getTourPackageId() : null;
            items.add(new RevenueDrilldownResponse.RevenueDrilldownItem(
                    contract.getId(),
                    booking != null ? booking.getId() : null,
                    packageId,
                    packageId != null ? packageNames.get(packageId) : null,
                    schoolNameOf(contract),
                    contract.getConfirmedTotalAmount(),
                    contract.getConfirmedCurrency() != null ? contract.getConfirmedCurrency() : "VND",
                    contract.getRevenueRecognizedAt()));
        }
        return new RevenueDrilldownResponse(safeYear, safeMonth, items);
    }

    @Transactional(readOnly = true)
    public TourStatusAnalyticsResponse tourStatus(LocalDate from, LocalDate to, AnalyticsScope scope) {
        DateRange range = resolveRange(from, to);

        if (scope.isSales()) {
            Map<BookingStatus, Long> bookingCounts = new EnumMap<>(BookingStatus.class);
            for (BookingStatus status : BookingStatus.values()) {
                bookingCounts.put(status, 0L);
            }
            for (Booking booking : bookingsInRange(range, scope)) {
                bookingCounts.merge(booking.getStatus(), 1L, Long::sum);
            }
            List<TourStatusAnalyticsResponse.StatusCount> bookingStatuses = bookingCounts.entrySet().stream()
                    .filter(e -> e.getValue() > 0)
                    .sorted(Map.Entry.<BookingStatus, Long>comparingByValue().reversed())
                    .map(e -> new TourStatusAnalyticsResponse.StatusCount(e.getKey().name(), e.getValue()))
                    .toList();
            return new TourStatusAnalyticsResponse(bookingStatuses, List.of());
        }

        Map<String, Long> planCounts = new LinkedHashMap<>();
        for (OperationPlan plan : operationPlansInRange(range)) {
            planCounts.merge(plan.getStatus().name(), 1L, Long::sum);
        }
        List<TourStatusAnalyticsResponse.StatusCount> planStatuses = planCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new TourStatusAnalyticsResponse.StatusCount(e.getKey(), e.getValue()))
                .toList();
        return new TourStatusAnalyticsResponse(List.of(), planStatuses);
    }

    @Transactional(readOnly = true)
    public TourPackageStatsResponse tourPackages(LocalDate from, LocalDate to, int limit, AnalyticsScope scope) {
        DateRange range = resolveRange(from, to);
        int safeLimit = limit > 0 ? Math.min(limit, 50) : 20;

        Map<UUID, String> packageNames = packageNameMap();
        Map<UUID, long[]> bookingStats = new HashMap<>();
        for (Booking booking : bookingsInRange(range, scope)) {
            UUID packageId = booking.getTourPackageId();
            if (packageId == null) {
                continue;
            }
            long[] stats = bookingStats.computeIfAbsent(packageId, id -> new long[2]);
            stats[0]++;
            if (booking.getStatus() == BookingStatus.CONFIRMED
                    || booking.getStatus() == BookingStatus.COMPLETED) {
                stats[1]++;
            }
        }

        Map<UUID, BigDecimal> revenueByPackage = new HashMap<>();
        for (Contract contract : recognizedContractsInRange(range, scope)) {
            Booking booking = bookingOf(contract);
            if (booking == null || booking.getTourPackageId() == null || contract.getConfirmedTotalAmount() == null) {
                continue;
            }
            revenueByPackage.merge(booking.getTourPackageId(), contract.getConfirmedTotalAmount(), BigDecimal::add);
        }

        Map<UUID, FeedbackAgg> feedbackByPackage = scope.isTourManager()
                ? feedbackByPackage(range)
                : Map.of();

        List<TourPackageStatsResponse.TourPackageStatItem> items = bookingStats.entrySet().stream()
                .map(entry -> {
                    UUID packageId = entry.getKey();
                    long[] stats = entry.getValue();
                    FeedbackAgg fb = feedbackByPackage.getOrDefault(packageId, FeedbackAgg.EMPTY);
                    return new TourPackageStatsResponse.TourPackageStatItem(
                            packageId,
                            packageNames.getOrDefault(packageId, "Gói không tên"),
                            stats[0],
                            stats[1],
                            revenueByPackage.getOrDefault(packageId, BigDecimal.ZERO),
                            scope.isTourManager() ? fb.average() : null,
                            scope.isTourManager() ? fb.count() : 0);
                })
                .sorted(Comparator.comparingLong(TourPackageStatsResponse.TourPackageStatItem::bookingCount).reversed())
                .limit(safeLimit)
                .toList();

        return new TourPackageStatsResponse(items);
    }

    @Transactional(readOnly = true)
    public FeedbackAnalyticsResponse feedback(LocalDate from, LocalDate to, UUID tourPackageId, AnalyticsScope scope) {
        requireTourManagerAudience(scope, "Feedback analytics is Tour Manager-scoped");
        DateRange range = resolveRange(from, to);
        Map<UUID, String> packageNames = packageNameMap();
        Map<UUID, OperationPlan> plansById = operationPlanRepository.findAll().stream()
                .collect(Collectors.toMap(OperationPlan::getId, p -> p, (a, b) -> a));
        Map<UUID, Booking> bookingsById = bookingRepository.findAll().stream()
                .collect(Collectors.toMap(Booking::getId, b -> b, (a, b) -> a));

        long[] dist = new long[6];
        List<FeedbackAnalyticsResponse.FeedbackItem> recent = new ArrayList<>();
        long sum = 0;
        long count = 0;

        for (TourClosingChecklist checklist : checklistRepository.findAll()) {
            OperationPlan plan = plansById.get(checklist.getOperationPlanId());
            if (plan == null || !inRange(plan.getPlannedDate(), range)) {
                continue;
            }
            Booking booking = bookingsById.get(plan.getBookingId());
            UUID packageId = booking != null ? booking.getTourPackageId() : null;
            if (tourPackageId != null && !tourPackageId.equals(packageId)) {
                continue;
            }
            List<Map<String, Object>> feedbacks = checklist.getFeedbacks();
            if (feedbacks == null) {
                continue;
            }
            for (Map<String, Object> entry : feedbacks) {
                Integer rating = toInt(entry.get("rating"));
                if (rating == null || rating < 1 || rating > 5) {
                    continue;
                }
                Instant submittedAt = parseInstant(entry.get("submittedAt"));
                if (submittedAt != null) {
                    LocalDate submittedDate = submittedAt.atZone(VN_ZONE).toLocalDate();
                    if (submittedDate.isBefore(range.from()) || submittedDate.isAfter(range.to())) {
                        continue;
                    }
                }
                dist[rating]++;
                sum += rating;
                count++;
                recent.add(new FeedbackAnalyticsResponse.FeedbackItem(
                        checklist.getOperationPlanId(),
                        packageId,
                        packageId != null ? packageNames.get(packageId) : null,
                        stringOrNull(entry.get("actorRole")),
                        rating,
                        stringOrNull(entry.get("comment")),
                        submittedAt != null ? submittedAt.toString() : null));
            }
        }

        recent.sort(Comparator.comparing(
                FeedbackAnalyticsResponse.FeedbackItem::submittedAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        if (recent.size() > 50) {
            recent = recent.subList(0, 50);
        }

        List<FeedbackAnalyticsResponse.RatingBucket> buckets = new ArrayList<>();
        for (int r = 1; r <= 5; r++) {
            buckets.add(new FeedbackAnalyticsResponse.RatingBucket(r, dist[r]));
        }

        Double average = count == 0 ? null
                : BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP).doubleValue();

        return new FeedbackAnalyticsResponse(average, count, buckets, recent);
    }

    @Transactional(readOnly = true)
    public TourManagerDailyOpsResponse tourManagerDailyOps(LocalDate from, LocalDate to, AnalyticsScope scope) {
        requireTourManagerAudience(scope, "Daily ops is Tour Manager-scoped");

        LocalDate today = LocalDate.now(VN_ZONE);
        DateRange range = resolveRange(from, to);
        List<OperationPlan> plansInRange = operationPlansInRange(range);
        List<OperationPlan> allPlans = operationPlanRepository.findAll();
        List<TourClosingChecklist> checklists = checklistRepository.findAll();

        Map<UUID, TourClosingChecklist> checklistByPlan = checklists.stream()
                .collect(Collectors.toMap(TourClosingChecklist::getOperationPlanId, c -> c, (a, b) -> a));

        Map<UUID, OperationPlan> plansById = allPlans.stream()
                .collect(Collectors.toMap(OperationPlan::getId, plan -> plan, (a, b) -> a));
        Map<UUID, OperationPlan> planByBookingId = allPlans.stream()
                .filter(plan -> plan.getBookingId() != null)
                .collect(Collectors.toMap(OperationPlan::getBookingId, plan -> plan, (a, b) -> a));

        Set<UUID> incidentPlanIds = new HashSet<>();
        Set<UUID> openIncidentPlanIds = new HashSet<>();
        Map<UUID, Long> openIncidentsByPlan = new HashMap<>();
        for (IncidentReport incident : incidentReportRepository.findAll()) {
            UUID planId = incidentOperationPlanId(incident, plansById, planByBookingId);
            if (planId == null) {
                continue;
            }
            incidentPlanIds.add(planId);
            if (isOpenIncident(incident.getStatus())) {
                openIncidentPlanIds.add(planId);
                openIncidentsByPlan.merge(planId, 1L, Long::sum);
            }
        }

        long pendingApproval = allPlans.stream()
                .filter(plan -> plan.getStatus() == com.ventourkids.management.operationplan.entity.OperationPlanStatus.IN_REVIEW)
                .count();

        long overdueApproval = allPlans.stream()
                .filter(plan -> plan.getStatus() == com.ventourkids.management.operationplan.entity.OperationPlanStatus.IN_REVIEW)
                .filter(plan -> plan.getPlannedDate() != null && plan.getPlannedDate().isBefore(today))
                .count();

        long overduePostTourReports = allPlans.stream()
                .filter(plan -> plan.getStatus() == com.ventourkids.management.operationplan.entity.OperationPlanStatus.COMPLETED)
                .filter(plan -> plan.getPlannedDate() != null && plan.getPlannedDate().isBefore(today))
                .filter(plan -> {
                    TourClosingChecklist checklist = checklistByPlan.get(plan.getId());
                    return checklist == null || checklist.getStatus() != TourClosingStatus.COMPLETED;
                })
                .count();

        List<TourManagerDailyOpsResponse.DayLoad> dayLoads = new ArrayList<>();
        String hotspotDate = null;
        long hotspotCount = 0;
        for (int i = 0; i < 7; i++) {
            LocalDate day = today.plusDays(i);
            long count = allPlans.stream()
                    .filter(plan -> plan.getStatus() != com.ventourkids.management.operationplan.entity.OperationPlanStatus.CANCELLED)
                    .filter(plan -> day.equals(plan.getPlannedDate()))
                    .count();
            dayLoads.add(new TourManagerDailyOpsResponse.DayLoad(day.toString(), count));
            if (count > hotspotCount) {
                hotspotCount = count;
                hotspotDate = day.toString();
            }
        }

        FeedbackAnalyticsResponse feedback = feedback(range.from(), range.to(), null, scope);
        long lowRatingCount = feedback.ratingDistribution().stream()
                .filter(bucket -> bucket.rating() <= 3)
                .mapToLong(FeedbackAnalyticsResponse.RatingBucket::count)
                .sum();

        long plansWithIncident = plansInRange.stream()
                .map(OperationPlan::getId)
                .filter(incidentPlanIds::contains)
                .count();
        long totalPlans = plansInRange.size();
        double incidentRatePct = totalPlans == 0
                ? 0D
                : BigDecimal.valueOf(plansWithIncident * 100.0 / totalPlans)
                        .setScale(1, RoundingMode.HALF_UP)
                        .doubleValue();

        Map<UUID, Booking> bookingsById = bookingRepository.findAll().stream()
                .collect(Collectors.toMap(Booking::getId, b -> b, (a, b) -> a));
        Map<UUID, String> schoolNamesById = schoolRepository != null
                ? schoolRepository.findAll().stream().collect(Collectors.toMap(School::getId, School::getName, (a, b) -> a))
                : Map.of();
        Map<UUID, String> packageNames = packageNameMap();

        List<OperationPlan> operatingPlans = allPlans.stream()
                .filter(plan -> plan.getStatus() == com.ventourkids.management.operationplan.entity.OperationPlanStatus.IN_PROGRESS)
                .toList();

        long operatingToursCount = operatingPlans.size();
        long operatingStudentsCount = 0;
        List<TourManagerDailyOpsResponse.OperatingPlanItem> operatingPlanItems = new ArrayList<>();

        for (OperationPlan plan : operatingPlans) {
            Booking booking = bookingsById.get(plan.getBookingId());
            int studentCount = booking != null ? booking.getExpectedStudentCount() : 0;
            operatingStudentsCount += studentCount;

            String schoolName = booking != null && booking.getSchoolId() != null
                    ? schoolNamesById.get(booking.getSchoolId())
                    : null;
            UUID packageId = booking != null ? booking.getTourPackageId() : null;
            String packageName = packageId != null ? packageNames.get(packageId) : null;
            long incidentsCount = openIncidentsByPlan.getOrDefault(plan.getId(), 0L);

            operatingPlanItems.add(new TourManagerDailyOpsResponse.OperatingPlanItem(
                    plan.getId(),
                    plan.getBookingId(),
                    schoolName,
                    packageName,
                    plan.getPlannedDate() != null ? plan.getPlannedDate().toString() : null,
                    plan.getStatus().name(),
                    studentCount,
                    incidentsCount));
        }

        long totalStudentsInPeriod = plansInRange.stream()
                .mapToLong(plan -> {
                    Booking booking = bookingsById.get(plan.getBookingId());
                    return booking != null ? booking.getExpectedStudentCount() : 0;
                })
                .sum();

        TourManagerDailyOpsResponse.OperatingSummary operatingSummary = new TourManagerDailyOpsResponse.OperatingSummary(
                operatingToursCount,
                operatingStudentsCount,
                totalStudentsInPeriod,
                operatingPlanItems);

        return new TourManagerDailyOpsResponse(
                new TourManagerDailyOpsResponse.ActionRequired(pendingApproval, openIncidentPlanIds.size()),
                new TourManagerDailyOpsResponse.SlaSnapshot(overdueApproval, overduePostTourReports),
                new TourManagerDailyOpsResponse.NextSevenDays(dayLoads, hotspotDate, hotspotCount),
                new TourManagerDailyOpsResponse.QualitySnapshot(lowRatingCount, incidentRatePct, plansWithIncident, totalPlans),
                operatingSummary);
    }

    /**
     * Quality rate uses every incident on the tour. The open queue only keeps
     * incidents that still need action.
     */
    private static boolean isOpenIncident(IncidentStatus status) {
        return status == IncidentStatus.OPEN
                || status == IncidentStatus.ACKNOWLEDGED
                || status == IncidentStatus.ESCALATED;
    }

    private static UUID incidentOperationPlanId(
            IncidentReport incident,
            Map<UUID, OperationPlan> plansById,
            Map<UUID, OperationPlan> planByBookingId) {
        if (incident.getOperationPlanId() != null && plansById.containsKey(incident.getOperationPlanId())) {
            return incident.getOperationPlanId();
        }
        if (incident.getTourInstanceId() != null && plansById.containsKey(incident.getTourInstanceId())) {
            return incident.getTourInstanceId();
        }
        if (incident.getTourId() != null && plansById.containsKey(incident.getTourId())) {
            return incident.getTourId();
        }
        if (incident.getTourId() == null) {
            return null;
        }
        OperationPlan plan = planByBookingId.get(incident.getTourId());
        return plan != null ? plan.getId() : null;
    }

    private void requireTourManagerAudience(AnalyticsScope scope, String message) {
        if (!scope.isTourManager()) {
            throw new AppException("ANALYTICS_SCOPE_DENIED", message, HttpStatus.FORBIDDEN);
        }
    }

    private boolean matchesSalesFilter(Booking booking, AnalyticsScope scope) {
        if (scope.salesStaffProfileId() == null) {
            return true;
        }
        return scope.salesStaffProfileId().equals(booking.getSalesStaffProfileId());
    }

    private List<Contract> allRecognizedContracts(AnalyticsScope scope) {
        // Sales doanh số and TM doanh thu both drop cancelled HĐ (TERMINATED or booking CANCELLED).
        // Retained cash after cancel is cancellationIncome, not contract volume.
        return contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc().stream()
                .filter(c -> c.getConfirmedTotalAmount() != null && c.getRevenueRecognizedAt() != null)
                .filter(AnalyticsService::countsTowardContractVolume)
                .filter(c -> {
                    if (scope.salesStaffProfileId() == null) {
                        return true;
                    }
                    Booking booking = bookingOf(c);
                    return booking != null && matchesSalesFilter(booking, scope);
                })
                .toList();
    }

    static boolean countsTowardContractVolume(Contract contract) {
        if (contract.getStatus() == ContractStatus.TERMINATED) {
            return false;
        }
        Booking booking = bookingOf(contract);
        return booking == null || booking.getStatus() != BookingStatus.CANCELLED;
    }

    private CancellationIncomeAgg cancellationIncomeInRange(DateRange range, AnalyticsScope scope) {
        Map<UUID, Booking> bookingsById = bookingRepository.findAll().stream()
                .collect(Collectors.toMap(Booking::getId, b -> b, (a, b) -> a));
        Map<UUID, LocalDate> plannedByBooking = scope.isTourManager() ? plannedDateByBookingId() : Map.of();

        BigDecimal total = BigDecimal.ZERO;
        long count = 0;
        for (TourCancellation row : tourCancellationRepository.findByStatusOrderByCreatedAtDesc(
                TourCancellationStatus.EXECUTED)) {
            Booking booking = bookingsById.get(row.getBookingId());
            if (booking == null || !matchesSalesFilter(booking, scope)) {
                continue;
            }
            if (scope.isSales()) {
                if (row.getExecutedAt() == null) {
                    continue;
                }
                LocalDate executedDay = row.getExecutedAt().atZone(VN_ZONE).toLocalDate();
                if (!inRange(executedDay, range)) {
                    continue;
                }
            } else {
                LocalDate tourDate = plannedByBooking.get(booking.getId());
                if (tourDate == null) {
                    tourDate = booking.getDesiredTourDate();
                }
                if (!inRange(tourDate, range)) {
                    continue;
                }
            }
            total = total.add(retainedAmount(row));
            count++;
        }
        return new CancellationIncomeAgg(total.setScale(2, RoundingMode.HALF_UP), count);
    }

    static BigDecimal retainedAmount(TourCancellation row) {
        BigDecimal paid = row.getAmountPaid() != null ? row.getAmountPaid() : BigDecimal.ZERO;
        BigDecimal refund = row.getActualRefund() != null ? row.getActualRefund() : BigDecimal.ZERO;
        return paid.subtract(refund).max(BigDecimal.ZERO);
    }

    private record CancellationIncomeAgg(BigDecimal amount, long count) {
    }

    private List<Contract> recognizedContractsInRange(DateRange range, AnalyticsScope scope) {
        List<Contract> all = allRecognizedContracts(scope);
        if (scope.isSales()) {
            Instant fromInstant = range.from().atStartOfDay(VN_ZONE).toInstant();
            Instant toInstant = range.to().plusDays(1).atStartOfDay(VN_ZONE).toInstant();
            return all.stream()
                    .filter(c -> !c.getRevenueRecognizedAt().isBefore(fromInstant)
                            && c.getRevenueRecognizedAt().isBefore(toInstant))
                    .toList();
        }
        Map<UUID, LocalDate> plannedByBooking = plannedDateByBookingId();
        return all.stream()
                .filter(c -> inRange(operationalTourDate(c, plannedByBooking), range))
                .toList();
    }

    private Map<UUID, LocalDate> plannedDateByBookingId() {
        return operationPlanRepository.findAll().stream()
                .filter(p -> p.getBookingId() != null && p.getPlannedDate() != null)
                .collect(Collectors.toMap(OperationPlan::getBookingId, OperationPlan::getPlannedDate, (a, b) -> a));
    }

    private static LocalDate operationalTourDate(Contract contract, Map<UUID, LocalDate> plannedByBooking) {
        Booking booking = bookingOf(contract);
        if (booking == null) {
            return null;
        }
        LocalDate planned = plannedByBooking.get(booking.getId());
        return planned != null ? planned : booking.getDesiredTourDate();
    }

    private static LocalDate revenueBucketDate(
            Contract contract, AnalyticsScope scope, Map<UUID, LocalDate> plannedByBooking) {
        if (scope.isSales()) {
            if (contract.getRevenueRecognizedAt() == null) {
                return null;
            }
            return contract.getRevenueRecognizedAt().atZone(VN_ZONE).toLocalDate();
        }
        return operationalTourDate(contract, plannedByBooking);
    }

    /**
     * Conversion uses one booking population: tours in the date window.
     * A booking counts as converted when it already has a recognized, non-cancelled contract
     * — so converted ≤ eligible always, even if multiple HĐ rows exist or HĐ were signed earlier.
     */
    private BookingConversion bookingConversion(DateRange range, AnalyticsScope scope) {
        List<Booking> bookings = bookingsInRange(range, scope);
        Set<UUID> withContract = allRecognizedContracts(scope).stream()
                .map(AnalyticsService::bookingOf)
                .filter(Objects::nonNull)
                .map(Booking::getId)
                .collect(Collectors.toSet());
        long converted = bookings.stream().filter(booking -> withContract.contains(booking.getId())).count();
        return new BookingConversion(bookings.size(), converted);
    }

    private static BigDecimal sumConfirmedAmount(List<Contract> contracts) {
        return contracts.stream()
                .map(Contract::getConfirmedTotalAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<Booking> bookingsInRange(DateRange range, AnalyticsScope scope) {
        return bookingRepository.findAll().stream()
                .filter(b -> inRange(b.getDesiredTourDate(), range))
                .filter(b -> matchesSalesFilter(b, scope))
                .toList();
    }

    private List<OperationPlan> operationPlansInRange(DateRange range) {
        return operationPlanRepository.findAll().stream()
                .filter(p -> inRange(p.getPlannedDate(), range))
                .toList();
    }

    private Map<UUID, FeedbackAgg> feedbackByPackage(DateRange range) {
        Map<UUID, OperationPlan> plansById = operationPlanRepository.findAll().stream()
                .collect(Collectors.toMap(OperationPlan::getId, p -> p, (a, b) -> a));
        Map<UUID, Booking> bookingsById = bookingRepository.findAll().stream()
                .collect(Collectors.toMap(Booking::getId, b -> b, (a, b) -> a));
        Map<UUID, FeedbackAgg.Mutable> mutable = new HashMap<>();

        for (TourClosingChecklist checklist : checklistRepository.findAll()) {
            OperationPlan plan = plansById.get(checklist.getOperationPlanId());
            if (plan == null || !inRange(plan.getPlannedDate(), range)) {
                continue;
            }
            Booking booking = bookingsById.get(plan.getBookingId());
            if (booking == null || booking.getTourPackageId() == null) {
                continue;
            }
            UUID packageId = booking.getTourPackageId();
            FeedbackAgg.Mutable agg = mutable.computeIfAbsent(packageId, id -> new FeedbackAgg.Mutable());
            List<Map<String, Object>> feedbacks = checklist.getFeedbacks();
            if (feedbacks == null) {
                continue;
            }
            for (Map<String, Object> entry : feedbacks) {
                Integer rating = toInt(entry.get("rating"));
                if (rating != null && rating >= 1 && rating <= 5) {
                    agg.add(rating);
                }
            }
        }

        Map<UUID, FeedbackAgg> result = new HashMap<>();
        mutable.forEach((id, m) -> result.put(id, m.toAgg()));
        return result;
    }

    private FeedbackAgg aggregateFeedback(DateRange range, UUID tourPackageId, AnalyticsScope scope) {
        FeedbackAnalyticsResponse response = feedback(range.from(), range.to(), tourPackageId, scope);
        return new FeedbackAgg(response.averageRating(), response.ratingCount());
    }

    private Map<UUID, String> packageNameMap() {
        return tourPackageRepository.findAll().stream()
                .collect(Collectors.toMap(TourPackage::getId, TourPackage::getName, (a, b) -> a));
    }

    private static Booking bookingOf(Contract contract) {
        BookingVersion version = contract.getBookingVersion();
        return version != null ? version.getBooking() : null;
    }

    private static String schoolNameOf(Contract contract) {
        Map<String, String> vars = contract.getVariables();
        if (vars == null) {
            return null;
        }
        String name = vars.get("ten_truong");
        return StringUtils.hasText(name) ? name.trim() : null;
    }

    private static boolean inRange(LocalDate date, DateRange range) {
        return date != null && !date.isBefore(range.from()) && !date.isAfter(range.to());
    }

    private static DateRange resolveRange(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(VN_ZONE);
        LocalDate start = from != null ? from : LocalDate.of(today.getYear(), 1, 1);
        LocalDate end = to != null ? to : today;
        if (end.isBefore(start)) {
            LocalDate tmp = start;
            start = end;
            end = tmp;
        }
        return new DateRange(start, end);
    }

    private static Integer toInt(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Instant parseInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        try {
            return Instant.parse(String.valueOf(value));
        } catch (Exception ex) {
            return null;
        }
    }

    private static String stringOrNull(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() || "null".equalsIgnoreCase(text) ? null : text;
    }

    private record DateRange(LocalDate from, LocalDate to) {
    }

    private record BookingConversion(long eligible, long converted) {
    }

    private record FeedbackAgg(Double average, long count) {
        static final FeedbackAgg EMPTY = new FeedbackAgg(null, 0);

        static final class Mutable {
            long sum;
            long count;

            void add(int rating) {
                sum += rating;
                count++;
            }

            FeedbackAgg toAgg() {
                if (count == 0) {
                    return EMPTY;
                }
                double avg = BigDecimal.valueOf(sum)
                        .divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP)
                        .doubleValue();
                return new FeedbackAgg(avg, count);
            }
        }
    }
}
