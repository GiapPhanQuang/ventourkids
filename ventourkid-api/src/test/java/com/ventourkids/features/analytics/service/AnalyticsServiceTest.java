package com.ventourkids.features.analytics.service;

import com.ventourkids.features.analytics.dto.AnalyticsOverviewResponse;
import com.ventourkids.features.analytics.dto.FeedbackAnalyticsResponse;
import com.ventourkids.features.analytics.dto.MonthlyRevenueResponse;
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
import com.ventourkids.features.incident.entity.IncidentReport;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.repository.IncidentReportRepository;
import com.ventourkids.features.tourclosing.entity.TourClosingChecklist;
import com.ventourkids.features.tourclosing.repository.TourClosingChecklistRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    @Mock ContractRepository contractRepository;
    @Mock BookingRepository bookingRepository;
    @Mock TourCancellationRepository tourCancellationRepository;
    @Mock OperationPlanRepository operationPlanRepository;
    @Mock TourPackageRepository tourPackageRepository;
    @Mock TourClosingChecklistRepository checklistRepository;
    @Mock IncidentReportRepository incidentReportRepository;

    private AnalyticsService service;

    @BeforeEach
    void setUp() {
        service = new AnalyticsService(
                contractRepository,
                bookingRepository,
                tourCancellationRepository,
                operationPlanRepository,
                tourPackageRepository,
                checklistRepository,
                incidentReportRepository,
                null);
    }

    @Test
    void monthlyRevenue_bucketsByVnMonth_salesScope() {
        Contract jan = recognizedContract(
                ZonedDateTime.of(2026, 1, 15, 10, 0, 0, 0, VN).toInstant(),
                new BigDecimal("10000000"));
        Contract feb = recognizedContract(
                ZonedDateTime.of(2026, 2, 1, 8, 0, 0, 0, VN).toInstant(),
                new BigDecimal("5000000"));

        when(contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc())
                .thenReturn(List.of(jan, feb));

        MonthlyRevenueResponse response = service.monthlyRevenue(2026, AnalyticsScope.sales(null));

        assertThat(response.months().get(0).revenue()).isEqualByComparingTo("10000000");
        assertThat(response.months().get(1).revenue()).isEqualByComparingTo("5000000");
    }

    @Test
    void overview_salesUsesRecognitionDate_notTourDate() {
        UUID sales = UUID.randomUUID();
        Booking marchTour = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 3, 20), sales);
        Contract closedInJanuary = recognizedContract(
                ZonedDateTime.of(2026, 1, 10, 9, 0, 0, 0, VN).toInstant(),
                new BigDecimal("8000000"),
                marchTour);

        when(contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc())
                .thenReturn(List.of(closedInJanuary));
        when(bookingRepository.findAll()).thenReturn(List.of(marchTour));
        when(tourCancellationRepository.findByStatusOrderByCreatedAtDesc(TourCancellationStatus.EXECUTED))
                .thenReturn(List.of());

        AnalyticsOverviewResponse january = service.overview(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), AnalyticsScope.sales(sales));
        AnalyticsOverviewResponse march = service.overview(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), AnalyticsScope.sales(sales));

        assertThat(january.totalRevenue()).isEqualByComparingTo("8000000");
        assertThat(january.cancellationIncome()).isEqualByComparingTo("0");
        assertThat(january.eligibleBookingCount()).isZero();
        assertThat(january.convertedBookingCount()).isZero();
        assertThat(march.totalRevenue()).isEqualByComparingTo("0");
        assertThat(march.eligibleBookingCount()).isEqualTo(1);
        assertThat(march.convertedBookingCount()).isEqualTo(1);
    }

    @Test
    void overview_tmUsesTourDate_notRecognitionDate() {
        Booking marchTour = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 3, 20), null);
        Contract closedInJanuary = recognizedContract(
                ZonedDateTime.of(2026, 1, 10, 9, 0, 0, 0, VN).toInstant(),
                new BigDecimal("8000000"),
                marchTour);

        when(contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc())
                .thenReturn(List.of(closedInJanuary));
        when(operationPlanRepository.findAll()).thenReturn(List.of());
        when(bookingRepository.findAll()).thenReturn(List.of(marchTour));
        when(checklistRepository.findAll()).thenReturn(List.of());
        when(tourPackageRepository.findAll()).thenReturn(List.of());
        when(tourCancellationRepository.findByStatusOrderByCreatedAtDesc(TourCancellationStatus.EXECUTED))
                .thenReturn(List.of());

        AnalyticsOverviewResponse january = service.overview(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), AnalyticsScope.tourManager());
        AnalyticsOverviewResponse march = service.overview(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), AnalyticsScope.tourManager());

        assertThat(january.totalRevenue()).isEqualByComparingTo("0");
        assertThat(march.totalRevenue()).isEqualByComparingTo("8000000");
    }

    @Test
    void overview_salesExcludesOtherStaffContracts() {
        UUID mine = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Booking myBooking = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 2, 1), mine);
        Booking otherBooking = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 2, 1), other);
        Instant recognized = ZonedDateTime.of(2026, 2, 5, 10, 0, 0, 0, VN).toInstant();

        when(contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc())
                .thenReturn(List.of(
                        recognizedContract(recognized, new BigDecimal("3000000"), myBooking),
                        recognizedContract(recognized, new BigDecimal("9000000"), otherBooking)));
        when(bookingRepository.findAll()).thenReturn(List.of(myBooking, otherBooking));
        when(tourCancellationRepository.findByStatusOrderByCreatedAtDesc(TourCancellationStatus.EXECUTED))
                .thenReturn(List.of());

        AnalyticsOverviewResponse response = service.overview(
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28), AnalyticsScope.sales(mine));

        assertThat(response.totalRevenue()).isEqualByComparingTo("3000000");
        assertThat(response.recognizedContractCount()).isEqualTo(1);
        assertThat(response.convertedBookingCount()).isLessThanOrEqualTo(response.eligibleBookingCount());
    }

    @Test
    void overview_conversionCountsDistinctBookingsInSameWindow() {
        UUID sales = UUID.randomUUID();
        Booking januaryTour = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 1, 20), sales);
        Booking marchTour = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 3, 20), sales);
        Instant recognizedInJanuary = ZonedDateTime.of(2026, 1, 10, 9, 0, 0, 0, VN).toInstant();

        when(contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc())
                .thenReturn(List.of(
                        recognizedContract(recognizedInJanuary, new BigDecimal("4000000"), januaryTour),
                        recognizedContract(recognizedInJanuary, new BigDecimal("9000000"), marchTour)));
        when(bookingRepository.findAll()).thenReturn(List.of(januaryTour, marchTour));
        when(tourCancellationRepository.findByStatusOrderByCreatedAtDesc(TourCancellationStatus.EXECUTED))
                .thenReturn(List.of());

        AnalyticsOverviewResponse january = service.overview(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), AnalyticsScope.sales(sales));

        assertThat(january.recognizedContractCount()).isEqualTo(2);
        assertThat(january.eligibleBookingCount()).isEqualTo(1);
        assertThat(january.convertedBookingCount()).isEqualTo(1);
        assertThat(january.convertedBookingCount()).isLessThanOrEqualTo(january.eligibleBookingCount());
    }

    @Test
    void overview_salesAndTmExcludeTerminatedFromContractVolume() {
        UUID sales = UUID.randomUUID();
        Booking booking = booking(null, BookingStatus.CANCELLED, LocalDate.of(2026, 2, 20), sales);
        Instant recognized = ZonedDateTime.of(2026, 2, 5, 10, 0, 0, 0, VN).toInstant();
        Contract terminated = recognizedContract(recognized, new BigDecimal("10000000"), booking);
        terminated.setStatus(ContractStatus.TERMINATED);

        TourCancellation cancel = new TourCancellation();
        cancel.setId(UUID.randomUUID());
        cancel.setBookingId(booking.getId());
        cancel.setStatus(TourCancellationStatus.EXECUTED);
        cancel.setAmountPaid(new BigDecimal("3000000"));
        cancel.setActualRefund(new BigDecimal("500000"));
        cancel.setExecutedAt(ZonedDateTime.of(2026, 2, 10, 12, 0, 0, 0, VN).toInstant());

        when(contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc())
                .thenReturn(List.of(terminated));
        when(bookingRepository.findAll()).thenReturn(List.of(booking));
        when(tourCancellationRepository.findByStatusOrderByCreatedAtDesc(TourCancellationStatus.EXECUTED))
                .thenReturn(List.of(cancel));
        when(operationPlanRepository.findAll()).thenReturn(List.of());
        when(checklistRepository.findAll()).thenReturn(List.of());
        when(tourPackageRepository.findAll()).thenReturn(List.of());

        AnalyticsOverviewResponse salesOverview = service.overview(
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28), AnalyticsScope.sales(sales));
        assertThat(salesOverview.totalRevenue()).isEqualByComparingTo("0");
        assertThat(salesOverview.recognizedContractCount()).isZero();
        assertThat(salesOverview.cancellationIncome()).isEqualByComparingTo("2500000");

        AnalyticsOverviewResponse tmOverview = service.overview(
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28), AnalyticsScope.tourManager());
        assertThat(tmOverview.totalRevenue()).isEqualByComparingTo("0");
        assertThat(tmOverview.recognizedContractCount()).isZero();
        assertThat(tmOverview.cancellationIncome()).isEqualByComparingTo("2500000");
        assertThat(tmOverview.cancellationCount()).isEqualTo(1);
        assertThat(terminated.getRevenueRecognizedAt()).isEqualTo(recognized);
        assertThat(terminated.getConfirmedTotalAmount()).isEqualByComparingTo("10000000");
    }

    @Test
    void overview_salesAndTmExcludeCancelledBookingEvenIfContractStillSigned() {
        UUID sales = UUID.randomUUID();
        Booking booking = booking(null, BookingStatus.CANCELLED, LocalDate.of(2026, 3, 15), sales);
        Instant recognized = ZonedDateTime.of(2026, 3, 1, 10, 0, 0, 0, VN).toInstant();
        Contract stillSigned = recognizedContract(recognized, new BigDecimal("12000000"), booking);
        stillSigned.setStatus(ContractStatus.SIGNED);

        when(contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc())
                .thenReturn(List.of(stillSigned));
        when(bookingRepository.findAll()).thenReturn(List.of(booking));
        when(tourCancellationRepository.findByStatusOrderByCreatedAtDesc(TourCancellationStatus.EXECUTED))
                .thenReturn(List.of());
        when(operationPlanRepository.findAll()).thenReturn(List.of());
        when(checklistRepository.findAll()).thenReturn(List.of());
        when(tourPackageRepository.findAll()).thenReturn(List.of());

        AnalyticsOverviewResponse salesOverview = service.overview(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), AnalyticsScope.sales(sales));
        AnalyticsOverviewResponse tmOverview = service.overview(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), AnalyticsScope.tourManager());

        assertThat(salesOverview.totalRevenue()).isEqualByComparingTo("0");
        assertThat(salesOverview.recognizedContractCount()).isZero();
        assertThat(tmOverview.totalRevenue()).isEqualByComparingTo("0");
        assertThat(tmOverview.recognizedContractCount()).isZero();
    }

    @Test
    void monthlyRevenue_tmBucketsByTourDate() {
        Booking marchTour = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 3, 20), null);
        Contract closedInJanuary = recognizedContract(
                ZonedDateTime.of(2026, 1, 10, 9, 0, 0, 0, VN).toInstant(),
                new BigDecimal("8000000"),
                marchTour);

        when(contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc())
                .thenReturn(List.of(closedInJanuary));
        when(operationPlanRepository.findAll()).thenReturn(List.of());

        MonthlyRevenueResponse response = service.monthlyRevenue(2026, AnalyticsScope.tourManager());

        assertThat(response.months().get(0).revenue()).isEqualByComparingTo("0");
        assertThat(response.months().get(2).revenue()).isEqualByComparingTo("8000000");
        assertThat(response.months().get(2).contractCount()).isEqualTo(1);
    }

    @Test
    void tourStatus_salesReturnsBookingsOnly() {
        when(bookingRepository.findAll()).thenReturn(List.of(
                booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 3, 1), null)));

        TourStatusAnalyticsResponse response = service.tourStatus(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), AnalyticsScope.sales(null));

        assertThat(response.bookingStatuses()).isNotEmpty();
        assertThat(response.operationPlanStatuses()).isEmpty();
    }

    @Test
    void tourStatus_tmReturnsPlansOnly() {
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setStatus(OperationPlanStatus.PLANNING);
        plan.setPlannedDate(LocalDate.of(2026, 4, 1));
        when(operationPlanRepository.findAll()).thenReturn(List.of(plan));

        TourStatusAnalyticsResponse response = service.tourStatus(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), AnalyticsScope.tourManager());

        assertThat(response.bookingStatuses()).isEmpty();
        assertThat(response.operationPlanStatuses()).hasSize(1);
    }

    @Test
    void tourPackages_salesFiltersBySalesStaff() {
        UUID mine = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID popularId = UUID.randomUUID();
        UUID quietId = UUID.randomUUID();

        TourPackage popular = new TourPackage();
        popular.setId(popularId);
        popular.setName("Mine Tour");
        TourPackage quiet = new TourPackage();
        quiet.setId(quietId);
        quiet.setName("Other Tour");

        when(bookingRepository.findAll()).thenReturn(List.of(
                booking(popularId, BookingStatus.CONFIRMED, LocalDate.of(2026, 3, 1), mine),
                booking(quietId, BookingStatus.PENDING, LocalDate.of(2026, 4, 1), other)));
        when(tourPackageRepository.findAll()).thenReturn(List.of(popular, quiet));
        when(contractRepository.findByRevenueRecognizedAtIsNotNullOrderByRevenueRecognizedAtDesc())
                .thenReturn(List.of());

        TourPackageStatsResponse response = service.tourPackages(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 10, AnalyticsScope.sales(mine));

        assertThat(response.packages()).hasSize(1);
        assertThat(response.packages().get(0).tourPackageId()).isEqualTo(popularId);
        assertThat(response.packages().get(0).averageRating()).isNull();
    }

    @Test
    void feedback_empty_forTourManager() {
        when(operationPlanRepository.findAll()).thenReturn(List.of());
        when(bookingRepository.findAll()).thenReturn(List.of());
        when(checklistRepository.findAll()).thenReturn(List.of());
        when(tourPackageRepository.findAll()).thenReturn(List.of());

        FeedbackAnalyticsResponse response = service.feedback(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null, AnalyticsScope.tourManager());

        assertThat(response.ratingCount()).isZero();
    }

    @Test
    void feedback_deniedForSales() {
        assertThatThrownBy(() -> service.feedback(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null, AnalyticsScope.sales(null)))
                .hasMessageContaining("Tour Manager-scoped");
    }

    @Test
    void feedback_aggregatesRatingsFromChecklist() {
        UUID planId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID packageId = UUID.randomUUID();

        OperationPlan plan = new OperationPlan();
        plan.setId(planId);
        plan.setBookingId(bookingId);
        plan.setPlannedDate(LocalDate.of(2026, 6, 1));
        plan.setStatus(OperationPlanStatus.COMPLETED);

        Booking booking = booking(packageId, BookingStatus.COMPLETED, LocalDate.of(2026, 6, 1), null);
        booking.setId(bookingId);

        TourPackage pkg = new TourPackage();
        pkg.setId(packageId);
        pkg.setName("City Tour");

        Map<String, Object> entry = new HashMap<>();
        entry.put("rating", 5);
        entry.put("comment", "Great");
        entry.put("actorRole", "PARENT");
        entry.put("submittedAt", Instant.parse("2026-06-02T10:00:00Z").toString());

        TourClosingChecklist checklist = new TourClosingChecklist();
        checklist.setOperationPlanId(planId);
        checklist.setFeedbacks(new ArrayList<>(List.of(entry)));

        when(operationPlanRepository.findAll()).thenReturn(List.of(plan));
        when(bookingRepository.findAll()).thenReturn(List.of(booking));
        when(tourPackageRepository.findAll()).thenReturn(List.of(pkg));
        when(checklistRepository.findAll()).thenReturn(List.of(checklist));

        FeedbackAnalyticsResponse response = service.feedback(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null, AnalyticsScope.tourManager());

        assertThat(response.ratingCount()).isEqualTo(1);
        assertThat(response.averageRating()).isEqualTo(5.0);
    }

    private static Contract recognizedContract(Instant recognizedAt, BigDecimal amount) {
        return recognizedContract(recognizedAt, amount, null);
    }

    private static Contract recognizedContract(Instant recognizedAt, BigDecimal amount, Booking booking) {
        Contract contract = new Contract();
        contract.setId(UUID.randomUUID());
        contract.setStatus(ContractStatus.SIGNED);
        contract.setConfirmedTotalAmount(amount);
        contract.setRevenueRecognizedAt(recognizedAt);
        contract.setConfirmedCurrency("VND");
        if (booking != null) {
            BookingVersion version = new BookingVersion();
            version.setId(UUID.randomUUID());
            version.setBooking(booking);
            contract.setBookingVersion(version);
        }
        return contract;
    }

    @Test
    void tourManagerDailyOps_calculatesOperatingSummaryAndStudents() {
        UUID bookingId1 = UUID.randomUUID();
        UUID bookingId2 = UUID.randomUUID();

        Booking booking1 = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 6, 1), null);
        booking1.setId(bookingId1);
        booking1.setExpectedStudentCount(45);

        Booking booking2 = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 6, 2), null);
        booking2.setId(bookingId2);
        booking2.setExpectedStudentCount(30);

        OperationPlan plan1 = new OperationPlan();
        plan1.setId(UUID.randomUUID());
        plan1.setBookingId(bookingId1);
        plan1.setPlannedDate(LocalDate.of(2026, 6, 1));
        plan1.setStatus(OperationPlanStatus.IN_PROGRESS);

        OperationPlan plan2 = new OperationPlan();
        plan2.setId(UUID.randomUUID());
        plan2.setBookingId(bookingId2);
        plan2.setPlannedDate(LocalDate.of(2026, 6, 2));
        plan2.setStatus(OperationPlanStatus.APPROVED);

        when(operationPlanRepository.findAll()).thenReturn(List.of(plan1, plan2));
        when(checklistRepository.findAll()).thenReturn(List.of());
        when(incidentReportRepository.findAll()).thenReturn(List.of());
        when(bookingRepository.findAll()).thenReturn(List.of(booking1, booking2));

        var response = service.tourManagerDailyOps(
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30), AnalyticsScope.tourManager());

        assertThat(response.operatingSummary()).isNotNull();
        assertThat(response.operatingSummary().operatingToursCount()).isEqualTo(1);
        assertThat(response.operatingSummary().operatingStudentsCount()).isEqualTo(45);
        assertThat(response.operatingSummary().totalStudentsInPeriod()).isEqualTo(75);
        assertThat(response.operatingSummary().operatingPlans()).hasSize(1);
        assertThat(response.operatingSummary().operatingPlans().get(0).studentCount()).isEqualTo(45);
    }

    @Test
    void tourManagerDailyOps_countsResolvedIncidentsInQualityRate() {
        UUID bookingId1 = UUID.randomUUID();
        UUID bookingId2 = UUID.randomUUID();

        Booking booking1 = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 6, 1), null);
        booking1.setId(bookingId1);
        Booking booking2 = booking(null, BookingStatus.CONFIRMED, LocalDate.of(2026, 6, 2), null);
        booking2.setId(bookingId2);

        OperationPlan resolvedPlan = new OperationPlan();
        resolvedPlan.setId(UUID.randomUUID());
        resolvedPlan.setBookingId(bookingId1);
        resolvedPlan.setPlannedDate(LocalDate.of(2026, 6, 1));
        resolvedPlan.setStatus(OperationPlanStatus.COMPLETED);

        OperationPlan openPlan = new OperationPlan();
        openPlan.setId(UUID.randomUUID());
        openPlan.setBookingId(bookingId2);
        openPlan.setPlannedDate(LocalDate.of(2026, 6, 2));
        openPlan.setStatus(OperationPlanStatus.APPROVED);

        IncidentReport resolved = new IncidentReport();
        resolved.setTourId(bookingId1);
        resolved.setStatus(IncidentStatus.RESOLVED);

        IncidentReport open = new IncidentReport();
        open.setOperationPlanId(openPlan.getId());
        open.setStatus(IncidentStatus.OPEN);

        when(operationPlanRepository.findAll()).thenReturn(List.of(resolvedPlan, openPlan));
        when(checklistRepository.findAll()).thenReturn(List.of());
        when(incidentReportRepository.findAll()).thenReturn(List.of(resolved, open));
        when(bookingRepository.findAll()).thenReturn(List.of(booking1, booking2));
        when(tourPackageRepository.findAll()).thenReturn(List.of());

        var response = service.tourManagerDailyOps(
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30), AnalyticsScope.tourManager());

        assertThat(response.qualitySnapshot().totalPlans()).isEqualTo(2);
        assertThat(response.qualitySnapshot().plansWithIncident()).isEqualTo(2);
        assertThat(response.qualitySnapshot().incidentRatePct()).isEqualTo(100.0);
        assertThat(response.actionRequired().openIncidents()).isEqualTo(1);
    }

    private static Booking booking(UUID packageId, BookingStatus status, LocalDate date, UUID salesStaffId) {
        Booking booking = new Booking();
        booking.setId(UUID.randomUUID());
        booking.setTourPackageId(packageId);
        booking.setStatus(status);
        booking.setDesiredTourDate(date);
        booking.setSalesStaffProfileId(salesStaffId);
        return booking;
    }
}
