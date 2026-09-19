package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.BookingVersionVehicle;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.service.RosterAuthorizationService;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.repository.DestinationRepository;
import com.ventourkids.management.tourcatalog.entity.TourPackage;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.management.operationplan.dto.AssignLeadRequest;
import com.ventourkids.management.operationplan.dto.CreateCheckpointRequest;
import com.ventourkids.management.operationplan.dto.CreatePlanItemRequest;
import com.ventourkids.management.operationplan.dto.LockRosterRequest;
import com.ventourkids.management.operationplan.dto.OperationCheckpointResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanItemResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanSummaryResponse;
import com.ventourkids.management.operationplan.dto.OperationPrepTaskResponse;
import com.ventourkids.management.operationplan.dto.OperationVehicleResponse;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.dto.ReviewDecisionRequest;
import com.ventourkids.management.operationplan.dto.UpdateCheckpointRequest;
import com.ventourkids.management.operationplan.dto.UpdatePlanItemRequest;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskItem;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskSource;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.event.OperationPlanEvents;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.attendance.service.ActualHeadcountService;
import com.ventourkids.features.attendance.service.VehicleInspectionService;
import com.ventourkids.features.incident.service.IncidentService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class OperationPlanServiceImpl implements OperationPlanService {

    private static final Set<OperationPlanStatus> LOCKED_STATUSES = EnumSet.of(
            OperationPlanStatus.READY, OperationPlanStatus.IN_PROGRESS,
            OperationPlanStatus.COMPLETED, OperationPlanStatus.CANCELLED);

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String KIND_ATTENDANCE = "ATTENDANCE";
    private static final String KIND_VEHICLE_INSPECTION = "VEHICLE_INSPECTION";
    private static final String KIND_ACTUAL_HEADCOUNT = "ACTUAL_HEADCOUNT";
    public static final String ROSTER_CONFIRM_SCHOOL_ONLINE = "SCHOOL_ONLINE";
    public static final String ROSTER_CONFIRM_PHONE_PROXY = "PHONE_PROXY";

    private static final Set<String> SYSTEM_DUPLICATE_PREP_TITLES = Set.of(
            "Xác nhận sĩ số và chốt danh sách",
            "Phân xe và kiểm tra sức chứa",
            "Xác nhận HDV bật GPS điện thoại",
            "Xếp hướng dẫn viên lên từng xe",
            "Rà soát lịch trình và toạ độ",
            "Rà soát lịch trình và tọa độ",
            "Theo dõi đồng thuận khuôn mặt",
            "Hoàn tất đăng ký khuôn mặt còn thiếu");

    private final OperationPlanRepository operationPlanRepository;
    private final OperationCheckpointRepository operationCheckpointRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final OperationVehicleRosterRepository operationVehicleRosterRepository;
    private final OperationPlanItemRepository operationPlanItemRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final BookingRepository bookingRepository;
    private final SchoolRepository schoolRepository;
    private final SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    private final ActivityRepository activityRepository;
    private final DestinationRepository destinationRepository;
    private final TourPackageRepository tourPackageRepository;
    private final OperationPlanStateMachine stateMachine;
    private final OperationPlanReadyValidator readyValidator;
    private final OperationPlanExecutionService executionService;
    private final OperationResourceAvailabilityService resourceAvailabilityService;
    private final OperationVehicleService operationVehicleService;
    private final ApplicationEventPublisher eventPublisher;
    private final IncidentService incidentService;
    private final ActualHeadcountService actualHeadcountService;
    private final VehicleInspectionService vehicleInspectionService;
    private final RosterAuthorizationService rosterAuthorizationService;

    public OperationPlanServiceImpl(OperationPlanRepository operationPlanRepository,
            OperationCheckpointRepository operationCheckpointRepository,
            OperationVehicleRepository operationVehicleRepository,
            OperationVehicleRosterRepository operationVehicleRosterRepository,
            OperationPlanItemRepository operationPlanItemRepository,
            BookingRosterStudentRepository bookingRosterStudentRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            BookingVersionRepository bookingVersionRepository,
            BookingRepository bookingRepository,
            SchoolRepository schoolRepository,
            SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository,
            ActivityRepository activityRepository,
            DestinationRepository destinationRepository,
            TourPackageRepository tourPackageRepository,
            OperationPlanStateMachine stateMachine,
            OperationPlanReadyValidator readyValidator,
            OperationPlanExecutionService executionService,
            OperationResourceAvailabilityService resourceAvailabilityService,
            OperationVehicleService operationVehicleService,
            ApplicationEventPublisher eventPublisher,
            IncidentService incidentService,
            ActualHeadcountService actualHeadcountService,
            VehicleInspectionService vehicleInspectionService,
            RosterAuthorizationService rosterAuthorizationService) {
        this.operationPlanRepository = operationPlanRepository;
        this.operationCheckpointRepository = operationCheckpointRepository;
        this.operationVehicleRepository = operationVehicleRepository;
        this.operationVehicleRosterRepository = operationVehicleRosterRepository;
        this.operationPlanItemRepository = operationPlanItemRepository;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.bookingRepository = bookingRepository;
        this.schoolRepository = schoolRepository;
        this.schoolRepresentativeProfileRepository = schoolRepresentativeProfileRepository;
        this.activityRepository = activityRepository;
        this.destinationRepository = destinationRepository;
        this.tourPackageRepository = tourPackageRepository;
        this.stateMachine = stateMachine;
        this.readyValidator = readyValidator;
        this.executionService = executionService;
        this.resourceAvailabilityService = resourceAvailabilityService;
        this.operationVehicleService = operationVehicleService;
        this.eventPublisher = eventPublisher;
        this.incidentService = incidentService;
        this.actualHeadcountService = actualHeadcountService;
        this.vehicleInspectionService = vehicleInspectionService;
        this.rosterAuthorizationService = rosterAuthorizationService;
    }

    @Override
    @Transactional
    public OperationPlan ensureForConfirmedBooking(UUID bookingId, UUID bookingVersionId) {
        OperationPlan plan = operationPlanRepository.findByBookingId(bookingId)
                .orElseGet(() -> createPlan(bookingId, bookingVersionId));
        seedCheckpointsIfEmpty(plan, bookingVersionId);
        seedVehiclesIfEmpty(plan, bookingVersionId);
        dedupeCheckpointsBySortOrder(plan.getId());
        seedBoardingAttendanceIfEmpty(plan);
        dedupeBoardingAttendance(plan.getId());
        pruneDuplicateSystemPrepTasks(plan);
        backfillSchoolCoordsOnSchoolSlots(plan);
        return plan;
    }

    private OperationPlan createPlan(UUID bookingId, UUID bookingVersionId) {
        OperationPlan plan = new OperationPlan();
        plan.setBookingId(bookingId);
        plan.setBookingVersionId(bookingVersionId);
        plan.setStatus(OperationPlanStatus.PENDING_PLANNING);
        // planned_date khởi tạo từ ngày mong muốn của booking (tách cột — ADR-OPPLAN-state-machine-and-seed §D2)
        bookingRepository.findById(bookingId)
                .ifPresent(b -> plan.setPlannedDate(b.getDesiredTourDate()));
        return operationPlanRepository.save(plan);
    }

    /**
     * Seed operation_checkpoints từ {@code booking_versions.itinerary} (JSONB) của bản đề xuất
     * được chấp nhận. Idempotent: chỉ seed khi plan chưa có checkpoint nào.
     */
    private void seedCheckpointsIfEmpty(OperationPlan plan, UUID bookingVersionId) {
        if (bookingVersionId == null) {
            return;
        }
        if (operationCheckpointRepository.existsByOperationPlanId(plan.getId())) {
            return;
        }
        List<BookingItineraryItem> items = bookingVersionRepository.findById(bookingVersionId)
                .map(BookingVersion::getItineraryItems)
                .orElse(List.of())
                .stream()
                .sorted(java.util.Comparator
                        .comparingInt(BookingItineraryItem::getSortOrder)
                        .thenComparing(BookingItineraryItem::getStartDatetime,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .toList();
        if (items.isEmpty()) {
            return;
        }
        Map<UUID, Activity> activitiesById = activityRepository
                .findAllById(items.stream()
                        .map(BookingItineraryItem::getActivityId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Activity::getId, a -> a));

        School school = resolveSchoolForPlan(plan);

        int order = 0;
        for (BookingItineraryItem item : items) {
            OperationCheckpoint cp = new OperationCheckpoint();
            cp.setOperationPlanId(plan.getId());
            cp.setSortOrder(order++);
            cp.setKind(item.getKind() != null ? item.getKind().name() : ActivityKind.NORMAL.name());
            cp.setActivityId(item.getActivityId());
            cp.setName(resolveCheckpointName(item, activitiesById));
            cp.setDescription(item.getDescription());
            cp.setPlannedStart(item.getStartDatetime());
            // NORMAL + activity → coords từ destination catalog.
            // PICKUP/DROPOFF → coords từ schools.latitude/longitude (Map4D / managed create).
            Activity activity = item.getActivityId() != null ? activitiesById.get(item.getActivityId()) : null;
            if (activity != null && activity.getDestination() != null) {
                cp.setDestinationId(activity.getDestination().getId());
                cp.setLatitude(activity.getDestination().getLatitude());
                cp.setLongitude(activity.getDestination().getLongitude());
            } else if (isSchoolSlotKind(cp.getKind()) && school != null) {
                cp.setLatitude(school.getLatitude());
                cp.setLongitude(school.getLongitude());
            }
            operationCheckpointRepository.save(cp);
        }
    }

    /** Load school linked to the booking so PICKUP/DROPOFF can inherit Map4D coords. */
    private School resolveSchoolForPlan(OperationPlan plan) {
        if (plan.getBookingId() == null) {
            return null;
        }
        return bookingRepository.findById(plan.getBookingId())
                .map(Booking::getSchoolId)
                .flatMap(schoolRepository::findById)
                .orElse(null);
    }

    private static boolean isSchoolSlotKind(String kind) {
        return "PICKUP".equalsIgnoreCase(kind) || "DROPOFF".equalsIgnoreCase(kind);
    }

    /** Ưu tiên title của itinerary; slot đón/trả có tên hệ thống; NORMAL fallback tên Activity. */
    private String resolveCheckpointName(BookingItineraryItem item, Map<UUID, Activity> activitiesById) {
        if (item.getTitle() != null && !item.getTitle().isBlank()) {
            return item.getTitle();
        }
        ActivityKind kind = item.getKind();
        if (kind == ActivityKind.PICKUP) {
            return "Đón học sinh tại trường";
        }
        if (kind == ActivityKind.DROPOFF) {
            return "Trả học sinh tại trường";
        }
        if (item.getActivityId() != null) {
            Activity activity = activitiesById.get(item.getActivityId());
            if (activity != null && activity.getName() != null && !activity.getName().isBlank()) {
                return activity.getName();
            }
        }
        return "Checkpoint";
    }

    /**
     * Seed operation_vehicles từ {@code booking_versions.vehicles} JSONB — mỗi dòng {@code quantity}
     * tạo {@code quantity} bản ghi rỗng biển số/tài xế để operator điền dần.
     */
    private void seedVehiclesIfEmpty(OperationPlan plan, UUID bookingVersionId) {
        if (bookingVersionId == null) {
            return;
        }
        if (operationVehicleRepository.existsByOperationPlanId(plan.getId())) {
            return;
        }
        List<BookingVersionVehicle> lines = bookingVersionRepository.findById(bookingVersionId)
                .map(BookingVersion::getVehicles)
                .orElse(List.of())
                .stream()
                .sorted(java.util.Comparator.comparingInt(BookingVersionVehicle::getSortOrder))
                .toList();
        for (BookingVersionVehicle line : lines) {
            for (int i = 0; i < Math.max(line.getQuantity(), 0); i++) {
                OperationVehicle vehicle = new OperationVehicle();
                vehicle.setOperationPlanId(plan.getId());
                vehicle.setVehicleType(line.getVehicleType());
                operationVehicleRepository.save(vehicle);
            }
        }
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse getDetail(UUID planId) {
        OperationPlan plan = getOrThrow(planId);
        // Only seed when empty — avoid long write TX on every workspace open (remote DB).
        if (!operationCheckpointRepository.existsByOperationPlanId(planId)
                || !operationVehicleRepository.existsByOperationPlanId(planId)) {
            backfillSeedIfEmpty(plan);
        }
        return toDetail(plan);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse getDetailByBooking(UUID bookingId, UUID actorAccountId,
            Set<String> authorities) {
        assertCanViewPlanByBooking(bookingId, actorAccountId, authorities);
        OperationPlan plan = operationPlanRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found for booking", HttpStatus.NOT_FOUND));
        if (!operationCheckpointRepository.existsByOperationPlanId(plan.getId())
                || !operationVehicleRepository.existsByOperationPlanId(plan.getId())) {
            backfillSeedIfEmpty(plan);
        }
        return toDetail(plan);
    }

    @Override
    @Transactional(readOnly = true)
    public void assertCanViewPlanDocuments(UUID planId, UUID actorAccountId, Set<String> authorities) {
        OperationPlan plan = operationPlanRepository.findById(planId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND", "Operation plan not found",
                        HttpStatus.NOT_FOUND));
        assertCanViewPlanByBooking(plan.getBookingId(), actorAccountId, authorities);
    }

    /**
     * Ops with OPERATIONPLAN_* may read any plan. School / limited actors must pass the same
     * booking school scope as roster APIs (no cross-school leakage).
     */
    private void assertCanViewPlanByBooking(UUID bookingId, UUID actorAccountId, Set<String> authorities) {
        if (authorities != null && (authorities.contains("OPERATIONPLAN_VIEW")
                || authorities.contains("OPERATIONPLAN_MANAGE")
                || authorities.contains("OPERATIONPLAN_APPROVE"))) {
            return;
        }
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new AppException("OPPLAN_BOOKING_NOT_FOUND",
                        "Booking not found for this operation plan", HttpStatus.NOT_FOUND));
        if (!rosterAuthorizationService.canImportRosterForBooking(actorAccountId, authorities, booking)) {
            throw new AppException("OPPLAN_VIEW_FORBIDDEN",
                    "You are not authorized to view the operation plan for this booking",
                    HttpStatus.FORBIDDEN);
        }
    }

    /**
     * Tự chữa lành lịch trình/xe khi mở workspace: một số plan cũ được tạo lúc booking version chưa
     * có itinerary (hoặc plan chưa gắn bookingVersionId) nên checkpoints rỗng và không bao giờ được
     * seed lại — {@link #ensureForConfirmedBooking} chỉ chạy khi ký hợp đồng/import roster. Ở đây ta
     * resolve version chấp nhận của booking rồi seed idempotent (chỉ ghi khi đang trống).
     */
    private void backfillSeedIfEmpty(OperationPlan plan) {
        boolean checkpointsEmpty = !operationCheckpointRepository.existsByOperationPlanId(plan.getId());
        boolean vehiclesEmpty = !operationVehicleRepository.existsByOperationPlanId(plan.getId());
        if (checkpointsEmpty || vehiclesEmpty) {
            UUID versionId = resolveBookingVersionIdForSeed(plan);
            if (versionId != null && !versionId.equals(plan.getBookingVersionId())) {
                plan.setBookingVersionId(versionId);
                operationPlanRepository.save(plan);
            }
            if (versionId != null) {
                seedCheckpointsIfEmpty(plan, versionId);
                seedVehiclesIfEmpty(plan, versionId);
            }
        }
        // React Strict Mode / double-fetch can race two seeds — collapse duplicates then fill gaps.
        dedupeCheckpointsBySortOrder(plan.getId());
        seedBoardingAttendanceIfEmpty(plan);
        dedupeBoardingAttendance(plan.getId());
        // Plans seeded before school-coords inheritance: fill PICKUP/DROPOFF if still blank.
        backfillSchoolCoordsOnSchoolSlots(plan);
        pruneDuplicateSystemPrepTasks(plan);
    }

    private void pruneDuplicateSystemPrepTasks(OperationPlan plan) {
        if (plan.getPrepTasks() == null || plan.getPrepTasks().isEmpty()) {
            return;
        }
        boolean removed = plan.getPrepTasks().removeIf(task ->
                task.getSource() == OperationPrepTaskSource.SEEDED
                        && task.getSourceServiceItemId() == null
                        && task.getTitle() != null
                        && SYSTEM_DUPLICATE_PREP_TITLES.contains(task.getTitle().trim()));
        if (removed) {
            operationPlanRepository.save(plan);
        }
    }

    /**
     * For checkpoints already seeded without coords: copy school lat/lng onto PICKUP/DROPOFF
     * when the school row has coordinates and the checkpoint is still blank.
     */
    private void backfillSchoolCoordsOnSchoolSlots(OperationPlan plan) {
        School school = resolveSchoolForPlan(plan);
        if (school == null || school.getLatitude() == null || school.getLongitude() == null) {
            return;
        }
        List<OperationCheckpoint> checkpoints =
                operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        for (OperationCheckpoint cp : checkpoints) {
            if (!isSchoolSlotKind(cp.getKind())) {
                continue;
            }
            if (cp.getLatitude() != null && cp.getLongitude() != null) {
                continue;
            }
            cp.setLatitude(school.getLatitude());
            cp.setLongitude(school.getLongitude());
            operationCheckpointRepository.save(cp);
        }
    }

    /**
     * Luôn ưu tiên bản đề xuất {@link BookingVersionStatus#ACCEPTED} khi seed/backfill — đúng nguồn
     * Sales/trường đã chốt. {@code plan.bookingVersionId} cũ có thể trỏ nhầm bản SENT/trống itinerary.
     */
    private UUID resolveBookingVersionIdForSeed(OperationPlan plan) {
        return bookingVersionRepository
                .findByBooking_IdAndStatus(plan.getBookingId(), BookingVersionStatus.ACCEPTED)
                .map(BookingVersion::getId)
                .orElse(plan.getBookingVersionId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<OperationPlanSummaryResponse> findQueue(OperationPlanStatus status, boolean unassignedOnly,
            UUID mineOperatorProfileId) {
        List<OperationPlan> plans;
        if (unassignedOnly) {
            plans = operationPlanRepository.findByStatusAndLeadOperatorStaffProfileIdIsNullOrderByPlannedDateAsc(
                    status != null ? status : OperationPlanStatus.PENDING_PLANNING);
        } else if (mineOperatorProfileId != null) {
            plans = operationPlanRepository.findByLeadOperatorStaffProfileIdOrderByPlannedDateAsc(
                    mineOperatorProfileId);
        } else if (status != null) {
            plans = operationPlanRepository.findByStatusOrderByPlannedDateAsc(status);
        } else {
            plans = operationPlanRepository.findAll();
        }

        // Resolve school name/sĩ số best-effort cho DataGrid (EDS-003 §3.1) — batch tránh N+1.
        Map<UUID, Booking> bookingsById = bookingRepository
                .findAllById(plans.stream().map(OperationPlan::getBookingId).toList())
                .stream().collect(Collectors.toMap(Booking::getId, b -> b));
        Map<UUID, String> schoolNamesById = schoolRepository
                .findAllById(bookingsById.values().stream().map(Booking::getSchoolId).filter(Objects::nonNull).toList())
                .stream().collect(Collectors.toMap(School::getId, School::getName));
        Map<UUID, String> tourNamesById = tourPackageRepository
                .findAllById(bookingsById.values().stream().map(Booking::getTourPackageId).filter(Objects::nonNull).toList())
                .stream().collect(Collectors.toMap(TourPackage::getId, TourPackage::getName));

        return plans.stream()
                .map(p -> {
                    Booking booking = bookingsById.get(p.getBookingId());
                    String schoolName = booking != null ? schoolNamesById.get(booking.getSchoolId()) : null;
                    String tourName = booking != null && booking.getTourPackageId() != null
                            ? tourNamesById.get(booking.getTourPackageId())
                            : null;
                    Integer studentCount = booking != null ? booking.getExpectedStudentCount() : null;
                    Integer teacherCount = booking != null ? booking.getExpectedTeacherCount() : null;
                    Integer parentCount = booking != null ? booking.getExpectedParentCount() : null;
                    return new OperationPlanSummaryResponse(p.getId(), p.getBookingId(), p.getStatus().name(),
                            p.getPlannedDate(), p.getLeadOperatorStaffProfileId(), schoolName, tourName, studentCount,
                            teacherCount, parentCount);
                })
                .toList();
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse claim(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId) {
        OperationPlan plan = getOrThrow(planId);
        requireLeadChangeAllowed(plan);
        if (plan.getLeadOperatorStaffProfileId() != null) {
            throw new AppException("OPPLAN_ALREADY_CLAIMED",
                    "This operation plan already has a lead operator", HttpStatus.CONFLICT);
        }
        plan.setLeadOperatorStaffProfileId(actorOperatorProfileId);
        stateMachine.transition(plan, OperationPlanTransitionEvent.CLAIM, actorAccountId, null);
        OperationPlan saved = operationPlanRepository.save(plan);
        eventPublisher.publishEvent(new OperationPlanEvents.Claimed(
                saved.getId(), actorOperatorProfileId, actorAccountId, Instant.now()));
        return toDetail(saved);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse assignLead(UUID planId, AssignLeadRequest req, UUID tmAccountId) {
        OperationPlan plan = getOrThrow(planId);
        requireLeadChangeAllowed(plan);
        UUID newLead = req.getOperatorProfileId();
        UUID previousLead = plan.getLeadOperatorStaffProfileId();
        boolean isReassign = previousLead != null;
        if (isReassign) {
            if (previousLead.equals(newLead)) {
                throw new AppException("OPPLAN_LEAD_UNCHANGED",
                        "Choose a different lead operator", HttpStatus.CONFLICT);
            }
            if (req.getReason() == null || req.getReason().isBlank()) {
                throw new AppException("OPPLAN_LEAD_REASON_REQUIRED",
                        "A reason is required when changing the lead operator", HttpStatus.BAD_REQUEST);
            }
        }
        // Override thuần đổi lead, KHÔNG đi qua state machine — đây không phải 1 transition status
        // (ADR-OPPLAN-operator-self-claim §Decision 3), nên ghi history tay với from=to=status hiện
        // tại để vẫn có dấu vết ai đổi lead khi nào (BR-118) mà không cần bảng audit riêng.
        plan.setLeadOperatorStaffProfileId(newLead);
        OperationPlan saved = operationPlanRepository.save(plan);
        stateMachine.recordLeadReassignment(saved, tmAccountId,
                isReassign ? req.getReason().trim() : req.getReason());
        return toDetail(saved);
    }

    /** COMPLETED / CANCELLED plans keep ownership frozen (sale + lead). */
    private void requireLeadChangeAllowed(OperationPlan plan) {
        if (plan.getStatus() == OperationPlanStatus.COMPLETED
                || plan.getStatus() == OperationPlanStatus.CANCELLED) {
            throw new AppException("OPPLAN_LEAD_LOCKED",
                    "Cannot change lead operator when the operation plan is "
                            + plan.getStatus().name(),
                    HttpStatus.CONFLICT);
        }
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse submitForReview(UUID planId, UUID actorAccountId,
            UUID actorOperatorProfileId, boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getOrThrow(planId);
        requireLeadOrManager(plan, actorOperatorProfileId, actorIsManagerOrAdmin);
        ReadyCheckResponse check = readyValidator.checkForReviewSubmission(plan);
        if (!check.ready()) {
            String missing = check.gates().stream()
                    .filter(g -> !g.passed())
                    .map(g -> g.code() + ": " + g.message())
                    .collect(java.util.stream.Collectors.joining(" | "));
            throw new AppException("OPPLAN_REVIEW_PRECONDITION_FAILED",
                    "Chưa thể gửi duyệt. Hoàn tất các điều kiện bắt buộc: " + missing,
                    HttpStatus.CONFLICT);
        }
        stateMachine.transition(plan, OperationPlanTransitionEvent.SUBMIT, actorAccountId, null);
        OperationPlan saved = operationPlanRepository.save(plan);
        eventPublisher.publishEvent(new OperationPlanEvents.SubmittedForReview(
                saved.getId(), actorAccountId, Instant.now()));
        return toDetail(saved);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse review(UUID planId, ReviewDecisionRequest req, UUID tmAccountId) {
        OperationPlan plan = getOrThrow(planId);
        OperationPlanTransitionEvent event = Boolean.TRUE.equals(req.getApprove())
                ? OperationPlanTransitionEvent.APPROVE : OperationPlanTransitionEvent.RETURN;
        if (event == OperationPlanTransitionEvent.APPROVE) {
            resourceAvailabilityService.validatePlanResources(plan);
        }
        stateMachine.transition(plan, event, tmAccountId, req.getNote());
        OperationPlan saved = operationPlanRepository.save(plan);
        eventPublisher.publishEvent(new OperationPlanEvents.ReviewDecided(
                saved.getId(),
                tmAccountId,
                event == OperationPlanTransitionEvent.APPROVE,
                req.getNote(),
                Instant.now()));
        return toDetail(saved);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse lockToReady(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getOrThrow(planId);
        requireLeadOrManager(plan, actorOperatorProfileId, actorIsManagerOrAdmin);
        ReadyCheckResponse check = readyValidator.check(plan);
        if (!check.ready()) {
            String missing = check.gates().stream()
                    .filter(g -> !g.passed())
                    .map(g -> g.code() + ": " + g.message())
                    .collect(Collectors.joining(" | "));
            throw new AppException("OPPLAN_READY_PRECONDITION_FAILED",
                    "Operation plan is not ready to lock: " + missing, HttpStatus.CONFLICT);
        }
        resourceAvailabilityService.validatePlanResources(plan);
        stateMachine.transition(plan, OperationPlanTransitionEvent.LOCK, actorAccountId, null);
        OperationPlan saved = operationPlanRepository.save(plan);
        eventPublisher.publishEvent(new OperationPlanEvents.Ready(saved.getId(), actorAccountId, Instant.now()));
        return toDetail(saved);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse lockRoster(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin, LockRosterRequest req) {
        OperationPlan plan = getOrThrow(planId);
        requireLeadOrManager(plan, actorOperatorProfileId, actorIsManagerOrAdmin);
        if (plan.getRosterLockedAt() != null) {
            throw new AppException("OPPLAN_ROSTER_ALREADY_LOCKED",
                    "Roster is already locked for this operation plan", HttpStatus.CONFLICT);
        }
        boolean hasActiveStudents = !bookingRosterStudentRepository
                .findByOperationPlan_IdAndRosterStatus(planId, RosterStatus.ACTIVE)
                .isEmpty();
        if (!hasActiveStudents) {
            throw new AppException("OPPLAN_ROSTER_EMPTY",
                    "Cannot lock an empty roster — import students first", HttpStatus.CONFLICT);
        }

        Booking booking = bookingRepository.findById(plan.getBookingId())
                .orElseThrow(() -> new AppException("OPPLAN_BOOKING_NOT_FOUND",
                        "Booking not found for this operation plan", HttpStatus.NOT_FOUND));
        boolean needsPhoneProxy = requiresPhoneProxyConfirmation(booking);

        if (needsPhoneProxy) {
            boolean attested = req != null && Boolean.TRUE.equals(req.getSchoolConfirmedViaPhone());
            if (!attested) {
                throw new AppException("OPPLAN_ROSTER_PHONE_ATTESTATION_REQUIRED",
                        "OFFLINE / unmanaged school contact requires schoolConfirmedViaPhone=true",
                        HttpStatus.CONFLICT);
            }
            if (plan.getSchoolRosterConfirmedAt() == null) {
                Instant now = Instant.now();
                plan.setSchoolRosterConfirmedAt(now);
                plan.setSchoolRosterConfirmedBy(actorAccountId);
                plan.setSchoolRosterConfirmationChannel(ROSTER_CONFIRM_PHONE_PROXY);
                String note = req.getConfirmationNote();
                if (note != null && !note.isBlank()) {
                    plan.setSchoolRosterConfirmationNote(note.trim());
                }
            }
        } else if (plan.getSchoolRosterConfirmedAt() == null) {
            throw new AppException("OPPLAN_ROSTER_NOT_CONFIRMED_BY_SCHOOL",
                    "School representative must confirm final student count before locking roster",
                    HttpStatus.CONFLICT);
        }

        plan.setRosterLockedAt(Instant.now());
        OperationPlan saved = operationPlanRepository.save(plan);
        stateMachine.recordRosterLock(saved, actorAccountId, null);
        return toDetail(saved);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse confirmRoster(UUID planId, UUID schoolRepProfileId, UUID actorAccountId) {
        OperationPlan plan = getOrThrow(planId);
        Booking booking = bookingRepository.findById(plan.getBookingId())
                .orElseThrow(() -> new AppException("OPPLAN_BOOKING_NOT_FOUND",
                        "Booking not found for this operation plan", HttpStatus.NOT_FOUND));

        SchoolRepresentativeProfile profile = schoolRepresentativeProfileRepository.findById(schoolRepProfileId)
                .orElseThrow(() -> new AppException("OPPLAN_SCHOOL_REP_NOT_FOUND",
                        "School representative profile not found", HttpStatus.NOT_FOUND));
        if (profile.getSchool() == null || booking.getSchoolId() == null
                || !booking.getSchoolId().equals(profile.getSchool().getId())) {
            throw new AppException("OPPLAN_ROSTER_CONFIRM_FORBIDDEN",
                    "You are not authorized to confirm roster for this school's booking",
                    HttpStatus.FORBIDDEN);
        }
        if (booking.getChannel() == BookingChannel.OFFLINE) {
            throw new AppException("OPPLAN_ROSTER_CONFIRM_OFFLINE_CHANNEL",
                    "OFFLINE bookings use Ops phone attestation when locking roster",
                    HttpStatus.CONFLICT);
        }

        long activeStudents = bookingRosterStudentRepository
                .countByOperationPlan_IdAndRosterStatus(planId, RosterStatus.ACTIVE);
        if (activeStudents <= 0) {
            throw new AppException("OPPLAN_ROSTER_EMPTY",
                    "Chưa có học sinh trong danh sách — cần import roster trước khi xác nhận sĩ số",
                    HttpStatus.CONFLICT);
        }

        if (plan.getSchoolRosterConfirmedAt() == null) {
            plan.setSchoolRosterConfirmedAt(Instant.now());
            plan.setSchoolRosterConfirmedBy(actorAccountId);
            plan.setSchoolRosterConfirmationChannel(ROSTER_CONFIRM_SCHOOL_ONLINE);
            plan = operationPlanRepository.save(plan);
            eventPublisher.publishEvent(new OperationPlanEvents.RosterConfirmedBySchool(
                    plan.getId(), booking.getId(), actorAccountId, Instant.now()));
        }
        return toDetail(plan);
    }

    private boolean requiresPhoneProxyConfirmation(Booking booking) {
        if (booking.getChannel() == BookingChannel.OFFLINE) {
            return true;
        }
        UUID schoolRepId = booking.getSchoolRepresentativeProfileId();
        if (schoolRepId == null) {
            return true;
        }
        return schoolRepresentativeProfileRepository.findById(schoolRepId)
                .map(p -> p.getAccount() == null)
                .orElse(true);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse startManually(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin, String reason) {
        OperationPlan plan = getOrThrow(planId);
        requireLeadOrManager(plan, actorOperatorProfileId, actorIsManagerOrAdmin);
        stateMachine.transition(plan, OperationPlanTransitionEvent.START, actorAccountId, reason);
        OperationPlan saved = operationPlanRepository.save(plan);
        return toDetail(saved);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse completeManually(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin, String reason, boolean overrideRequiredItems) {
        OperationPlan plan = getOrThrow(planId);
        requireLeadOrManager(plan, actorOperatorProfileId, actorIsManagerOrAdmin);
        List<UUID> incomplete = executionService.findIncompleteRequiredAttendanceItems(planId);
        if (!incomplete.isEmpty()) {
            boolean validOverride = actorIsManagerOrAdmin
                    && overrideRequiredItems
                    && reason != null
                    && !reason.isBlank();
            if (!validOverride) {
                throw new AppException("OPPLAN_REQUIRED_ATTENDANCE_INCOMPLETE",
                        "Required attendance items are incomplete: " + incomplete,
                        HttpStatus.CONFLICT);
            }
            reason = "[OVERRIDE_REQUIRED_ATTENDANCE] " + reason.trim()
                    + " | incompleteItems=" + incomplete;
        }
        stateMachine.transition(plan, OperationPlanTransitionEvent.COMPLETE, actorAccountId, reason);
        OperationPlan saved = operationPlanRepository.save(plan);
        incidentService.archiveIncidentsForCompletedPlan(saved.getId(), saved.getBookingId());
        return toDetail(saved);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse cancel(UUID planId, UUID actorAccountId, boolean actorIsManagerOrAdmin,
            String reason) {
        if (!actorIsManagerOrAdmin) {
            throw new AppException("OPPLAN_ACCESS_DENIED",
                    "Only Tour Manager or Admin may cancel an operation plan",
                    HttpStatus.FORBIDDEN);
        }
        OperationPlan plan = getOrThrow(planId);
        if (plan.getStatus() == OperationPlanStatus.IN_PROGRESS
                || plan.getStatus() == OperationPlanStatus.COMPLETED) {
            throw new AppException("OPPLAN_CANCEL_NOT_ALLOWED",
                    "Cannot cancel an operation plan that is already in progress or completed",
                    HttpStatus.CONFLICT);
        }
        if (plan.getStatus() == OperationPlanStatus.CANCELLED) {
            return toDetail(plan);
        }
        String effectiveReason = (reason != null && !reason.isBlank()) ? reason.trim() : "TOUR_CANCELLED";
        stateMachine.transition(plan, OperationPlanTransitionEvent.CANCEL, actorAccountId, effectiveReason);
        return toDetail(operationPlanRepository.save(plan));
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse completeFromClosingChecklist(
            UUID planId, UUID actorAccountId, String reason) {
        OperationPlan plan = getOrThrow(planId);
        if (plan.getStatus() != OperationPlanStatus.IN_PROGRESS) {
            throw new AppException("OPPLAN_INVALID_STATUS",
                    "Operation plan must be IN_PROGRESS to complete from closing",
                    HttpStatus.CONFLICT);
        }
        String effectiveReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "AUTO_COMPLETE_CLOSING_GATES";
        List<UUID> incomplete = executionService.findIncompleteRequiredAttendanceItems(planId);
        if (!incomplete.isEmpty()) {
            throw new AppException("OPPLAN_REQUIRED_ATTENDANCE_INCOMPLETE",
                    "Cannot complete from closing while required attendance is incomplete: " + incomplete,
                    HttpStatus.CONFLICT);
        }
        stateMachine.transition(plan, OperationPlanTransitionEvent.COMPLETE, actorAccountId, effectiveReason);
        OperationPlan saved = operationPlanRepository.save(plan);
        incidentService.archiveIncidentsForCompletedPlan(saved.getId(), saved.getBookingId());
        return toDetail(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ReadyCheckResponse checkReady(UUID planId) {
        OperationPlan plan = getOrThrow(planId);
        return plan.getStatus() == OperationPlanStatus.PLANNING
                ? readyValidator.checkForReviewSubmission(plan)
                : readyValidator.check(plan);
    }

    @Override
    @Transactional
    public OperationCheckpointResponse updateCheckpoint(UUID planId, UUID checkpointId,
            UpdateCheckpointRequest req, UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getOrThrow(planId);
        if (LOCKED_STATUSES.contains(plan.getStatus()) && !actorIsManagerOrAdmin) {
            throw new AppException("OPPLAN_LOCKED_CHANGE_FORBIDDEN",
                    "Operation plan is locked — only a Tour Manager/Admin may change it now (BR-36)",
                    HttpStatus.CONFLICT);
        }
        OperationCheckpoint cp = operationCheckpointRepository.findById(checkpointId)
                .orElseThrow(() -> new AppException("OPPLAN_CHECKPOINT_NOT_FOUND",
                        "Operation checkpoint not found", HttpStatus.NOT_FOUND));
        if (!cp.getOperationPlanId().equals(planId)) {
            throw new AppException("OPPLAN_CHECKPOINT_NOT_FOUND",
                    "Operation checkpoint does not belong to this plan", HttpStatus.NOT_FOUND);
        }
        if (req.getName() != null) {
            cp.setName(req.getName().trim());
        }
        if (req.getDescription() != null) {
            cp.setDescription(req.getDescription());
        }
        if (req.getPlannedStart() != null) {
            cp.setPlannedStart(req.getPlannedStart());
            resourceAvailabilityService.validatePlanResources(plan);
        }
        if (req.getLatitude() != null) {
            cp.setLatitude(req.getLatitude());
        }
        if (req.getLongitude() != null) {
            cp.setLongitude(req.getLongitude());
        }
        if (req.getMealAllergyConfirmed() != null) {
            if (!"MEAL".equalsIgnoreCase(cp.getKind())) {
                throw new AppException("OPPLAN_MEAL_ALLERGY_INVALID",
                        "Chỉ xác nhận dị ứng thực phẩm trên checkpoint loại MEAL", HttpStatus.BAD_REQUEST);
            }
            if (Boolean.TRUE.equals(req.getMealAllergyConfirmed())) {
                cp.setMealAllergyConfirmedAt(Instant.now());
                cp.setMealAllergyConfirmedBy(actorAccountId);
            } else {
                cp.setMealAllergyConfirmedAt(null);
                cp.setMealAllergyConfirmedBy(null);
            }
        }
        OperationCheckpoint saved = operationCheckpointRepository.save(cp);
        Map<UUID, ActivityMeta> savedMeta = loadActivityMeta(List.of(saved));
        return toCheckpointResponse(saved, savedMeta, loadDestinationNames(List.of(saved), savedMeta));
    }

    @Override
    @Transactional
    public OperationCheckpointResponse createCheckpoint(UUID planId, CreateCheckpointRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getOrThrow(planId);
        requirePlanEditable(plan, actorIsManagerOrAdmin);
        if (req == null) {
            throw new AppException("OPPLAN_CHECKPOINT_REQUEST_REQUIRED",
                    "Request body is required", HttpStatus.BAD_REQUEST);
        }

        List<OperationCheckpoint> existing = operationCheckpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(planId);
        Map<UUID, ActivityMeta> meta = loadActivityMeta(existing);
        Set<UUID> planDestinationIds = collectPlanDestinationIds(existing, meta);

        UUID activityId = null;
        UUID destinationId;
        String name;
        String description;
        Double latitude;
        Double longitude;

        if (req.getActivityId() != null) {
            Activity activity = activityRepository.findById(req.getActivityId())
                    .orElseThrow(() -> new AppException("OPPLAN_CHECKPOINT_ACTIVITY_NOT_FOUND",
                            "Activity not found", HttpStatus.NOT_FOUND));
            if (activity.getStatus() != ActivityStatus.ACTIVE) {
                throw new AppException("OPPLAN_CHECKPOINT_ACTIVITY_INACTIVE",
                        "Activity must be ACTIVE", HttpStatus.BAD_REQUEST);
            }
            ActivityKind activityKind = activity.getKind() == null ? ActivityKind.NORMAL : activity.getKind();
            if (activityKind == ActivityKind.PICKUP || activityKind == ActivityKind.DROPOFF) {
                throw new AppException("OPPLAN_CHECKPOINT_KIND_FORBIDDEN",
                        "Cannot add PICKUP/DROPOFF checkpoints via this API", HttpStatus.BAD_REQUEST);
            }
            Destination destination = activity.getDestination();
            if (destination == null || destination.getId() == null) {
                throw new AppException("OPPLAN_CHECKPOINT_DESTINATION_MISSING",
                        "Activity has no destination", HttpStatus.BAD_REQUEST);
            }
            destinationId = destination.getId();
            if (!planDestinationIds.contains(destinationId)) {
                throw new AppException("OPPLAN_CHECKPOINT_DESTINATION_NOT_ON_PLAN",
                        "Activity destination is not already on this plan — destinations stay fixed",
                        HttpStatus.BAD_REQUEST);
            }
            activityId = activity.getId();
            name = req.getName() != null && !req.getName().isBlank()
                    ? req.getName().trim()
                    : activity.getName();
            description = req.getDescription() != null ? req.getDescription() : activity.getDetail();
            latitude = destination.getLatitude();
            longitude = destination.getLongitude();
        } else {
            if (req.getDestinationId() == null) {
                throw new AppException("OPPLAN_CHECKPOINT_DESTINATION_REQUIRED",
                        "destinationId is required when activityId is omitted (free-form activity)",
                        HttpStatus.BAD_REQUEST);
            }
            if (req.getName() == null || req.getName().isBlank()) {
                throw new AppException("OPPLAN_CHECKPOINT_NAME_REQUIRED",
                        "name is required for free-form activity", HttpStatus.BAD_REQUEST);
            }
            destinationId = req.getDestinationId();
            if (!planDestinationIds.contains(destinationId)) {
                throw new AppException("OPPLAN_CHECKPOINT_DESTINATION_NOT_ON_PLAN",
                        "Destination is not already on this plan — destinations stay fixed",
                        HttpStatus.BAD_REQUEST);
            }
            Destination destination = destinationRepository.findById(destinationId)
                    .orElseThrow(() -> new AppException("OPPLAN_CHECKPOINT_DESTINATION_NOT_FOUND",
                            "Destination not found", HttpStatus.NOT_FOUND));
            name = req.getName().trim();
            description = req.getDescription();
            latitude = destination.getLatitude();
            longitude = destination.getLongitude();
            if (latitude == null || longitude == null) {
                OperationCheckpoint sibling = existing.stream()
                        .filter(cp -> destinationId.equals(resolveDestinationId(cp, meta)))
                        .filter(cp -> cp.getLatitude() != null && cp.getLongitude() != null)
                        .findFirst()
                        .orElse(null);
                if (sibling != null) {
                    latitude = sibling.getLatitude();
                    longitude = sibling.getLongitude();
                }
            }
        }

        int insertOrder = resolveInsertSortOrder(existing, meta, destinationId, req.getAfterCheckpointId());
        for (OperationCheckpoint cp : existing) {
            if (cp.getSortOrder() >= insertOrder) {
                cp.setSortOrder(cp.getSortOrder() + 1);
                operationCheckpointRepository.save(cp);
            }
        }

        OperationCheckpoint created = new OperationCheckpoint();
        created.setOperationPlanId(planId);
        created.setSortOrder(insertOrder);
        created.setKind(ActivityKind.NORMAL.name());
        created.setActivityId(activityId);
        created.setDestinationId(destinationId);
        created.setName(name != null && !name.isBlank() ? name : "Hoạt động");
        created.setDescription(description);
        created.setPlannedStart(req.getPlannedStart());
        created.setLatitude(latitude);
        created.setLongitude(longitude);
        OperationCheckpoint saved = operationCheckpointRepository.save(created);

        resyncBoardingAnchors(plan);
        Map<UUID, ActivityMeta> savedMeta = loadActivityMeta(List.of(saved));
        return toCheckpointResponse(saved, savedMeta, loadDestinationNames(List.of(saved), savedMeta));
    }

    @Override
    @Transactional
    public void deleteCheckpoint(UUID planId, UUID checkpointId, UUID actorAccountId,
            boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getOrThrow(planId);
        requirePlanEditable(plan, actorIsManagerOrAdmin);

        OperationCheckpoint target = operationCheckpointRepository.findById(checkpointId)
                .orElseThrow(() -> new AppException("OPPLAN_CHECKPOINT_NOT_FOUND",
                        "Operation checkpoint not found", HttpStatus.NOT_FOUND));
        if (!target.getOperationPlanId().equals(planId)) {
            throw new AppException("OPPLAN_CHECKPOINT_NOT_FOUND",
                    "Operation checkpoint does not belong to this plan", HttpStatus.NOT_FOUND);
        }
        if ("PICKUP".equalsIgnoreCase(target.getKind()) || "DROPOFF".equalsIgnoreCase(target.getKind())) {
            throw new AppException("OPPLAN_CHECKPOINT_KIND_FORBIDDEN",
                    "Cannot delete PICKUP/DROPOFF checkpoints", HttpStatus.CONFLICT);
        }

        List<OperationCheckpoint> all = operationCheckpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(planId);
        Map<UUID, ActivityMeta> meta = loadActivityMeta(all);
        String targetPlace = placeKey(target, meta);
        List<OperationCheckpoint> siblings = all.stream()
                .filter(cp -> placeKey(cp, meta).equals(targetPlace))
                .filter(cp -> !"PICKUP".equalsIgnoreCase(cp.getKind())
                        && !"DROPOFF".equalsIgnoreCase(cp.getKind()))
                .toList();
        if (siblings.size() <= 1) {
            throw new AppException("OPPLAN_CHECKPOINT_LAST_IN_DESTINATION",
                    "Cannot delete the last activity in a destination", HttpStatus.CONFLICT);
        }

        List<OperationPlanItem> anchored = operationPlanItemRepository
                .findByOperationPlanIdOrderBySortOrderAsc(planId).stream()
                .filter(item -> checkpointId.equals(item.getAnchorCheckpointId()))
                .toList();

        for (OperationPlanItem item : anchored) {
            if (executionService.hasRuntimeSessions(item.getId())) {
                throw new AppException("OPPLAN_CHECKPOINT_ALREADY_EXECUTED",
                        "Cannot delete a checkpoint that already has runtime sessions",
                        HttpStatus.CONFLICT);
            }
        }

        OperationCheckpoint fallback = siblings.stream()
                .filter(cp -> !cp.getId().equals(checkpointId))
                .reduce((a, b) -> b)
                .orElseThrow();

        List<OperationPlanItem> toSave = new ArrayList<>();
        List<OperationPlanItem> toDelete = new ArrayList<>();
        for (OperationPlanItem item : anchored) {
            if (item.isRequired()) {
                item.setAnchorCheckpointId(fallback.getId());
                item.setActivityId(fallback.getActivityId());
                if (KIND_ATTENDANCE.equals(item.getItemKind())) {
                    Map<String, Object> config = readConfig(item.getActiveConfig());
                    String leg = config.get("legType") == null ? "BOARDING" : config.get("legType").toString();
                    if ("BOARDING".equalsIgnoreCase(leg)) {
                        item.setTitle(boardingTitle(fallback, meta));
                    }
                }
                toSave.add(item);
            } else {
                toDelete.add(item);
            }
        }
        if (!toSave.isEmpty()) {
            operationPlanItemRepository.saveAll(toSave);
        }
        if (!toDelete.isEmpty()) {
            operationPlanItemRepository.deleteAll(toDelete);
        }

        operationCheckpointRepository.delete(target);

        List<OperationCheckpoint> remaining = operationCheckpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(planId);
        int order = 0;
        for (OperationCheckpoint cp : remaining) {
            if (cp.getSortOrder() != order) {
                cp.setSortOrder(order);
                operationCheckpointRepository.save(cp);
            }
            order++;
        }

        resyncBoardingAnchors(plan);
    }

    private int resolveInsertSortOrder(
            List<OperationCheckpoint> existing,
            Map<UUID, ActivityMeta> meta,
            UUID destinationId,
            UUID afterCheckpointId) {
        if (afterCheckpointId != null) {
            OperationCheckpoint after = existing.stream()
                    .filter(cp -> afterCheckpointId.equals(cp.getId()))
                    .findFirst()
                    .orElseThrow(() -> new AppException("OPPLAN_CHECKPOINT_AFTER_NOT_FOUND",
                            "afterCheckpointId not found on this plan", HttpStatus.BAD_REQUEST));
            if (!destinationId.equals(resolveDestinationId(after, meta))) {
                throw new AppException("OPPLAN_CHECKPOINT_AFTER_DESTINATION_MISMATCH",
                        "afterCheckpointId must belong to the same destination",
                        HttpStatus.BAD_REQUEST);
            }
            return after.getSortOrder() + 1;
        }

        int lastInDest = -1;
        for (OperationCheckpoint cp : existing) {
            if (destinationId.equals(resolveDestinationId(cp, meta))) {
                lastInDest = Math.max(lastInDest, cp.getSortOrder());
            }
        }
        if (lastInDest < 0) {
            throw new AppException("OPPLAN_CHECKPOINT_DESTINATION_NOT_ON_PLAN",
                    "Destination is not already on this plan — destinations stay fixed",
                    HttpStatus.BAD_REQUEST);
        }
        return lastInDest + 1;
    }

    private static Set<UUID> collectPlanDestinationIds(
            List<OperationCheckpoint> checkpoints, Map<UUID, ActivityMeta> meta) {
        Set<UUID> ids = new java.util.HashSet<>();
        for (OperationCheckpoint cp : checkpoints) {
            UUID destId = resolveDestinationId(cp, meta);
            if (destId != null) {
                ids.add(destId);
            }
        }
        return ids;
    }

    private static UUID resolveDestinationId(OperationCheckpoint cp, Map<UUID, ActivityMeta> meta) {
        if (cp.getDestinationId() != null) {
            return cp.getDestinationId();
        }
        if (cp.getActivityId() != null) {
            ActivityMeta m = meta.get(cp.getActivityId());
            if (m != null) {
                return m.destinationId();
            }
        }
        return null;
    }

    /**
     * Move required BOARDING attendance to the last checkpoint of each place (when a next place
     * exists), then fill any missing boarding/alighting seeds.
     */
    private void resyncBoardingAnchors(OperationPlan plan) {
        List<OperationCheckpoint> checkpoints = operationCheckpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        if (checkpoints.isEmpty()) {
            return;
        }
        Map<UUID, ActivityMeta> meta = loadActivityMeta(checkpoints);
        Map<String, OperationCheckpoint> lastOfPlace = new LinkedHashMap<>();
        Map<String, Boolean> placeHasNext = new LinkedHashMap<>();
        int i = 0;
        while (i < checkpoints.size()) {
            String place = placeKey(checkpoints.get(i), meta);
            int j = i;
            while (j + 1 < checkpoints.size()
                    && placeKey(checkpoints.get(j + 1), meta).equals(place)) {
                j++;
            }
            OperationCheckpoint last = checkpoints.get(j);
            lastOfPlace.put(place, last);
            placeHasNext.put(place, j + 1 < checkpoints.size()
                    && !"DROPOFF".equalsIgnoreCase(checkpoints.get(i).getKind()));
            i = j + 1;
        }

        List<OperationPlanItem> items = operationPlanItemRepository
                .findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        List<OperationPlanItem> dirty = new ArrayList<>();
        for (OperationPlanItem item : items) {
            if (!KIND_ATTENDANCE.equals(item.getItemKind()) || !item.isRequired()) {
                continue;
            }
            Map<String, Object> config = readConfig(item.getActiveConfig());
            Object leg = config.get("legType");
            String legType = leg == null ? "BOARDING" : leg.toString();
            if (!"BOARDING".equalsIgnoreCase(legType)) {
                continue;
            }
            UUID anchorId = item.getAnchorCheckpointId();
            if (anchorId == null) {
                continue;
            }
            OperationCheckpoint current = checkpoints.stream()
                    .filter(cp -> cp.getId().equals(anchorId))
                    .findFirst()
                    .orElse(null);
            if (current == null) {
                continue;
            }
            String place = placeKey(current, meta);
            OperationCheckpoint expected = lastOfPlace.get(place);
            if (expected == null || !Boolean.TRUE.equals(placeHasNext.get(place))) {
                continue;
            }
            if (!expected.getId().equals(anchorId)) {
                item.setAnchorCheckpointId(expected.getId());
                item.setActivityId(expected.getActivityId());
                item.setTitle(boardingTitle(expected, meta));
                dirty.add(item);
            }
        }
        if (!dirty.isEmpty()) {
            operationPlanItemRepository.saveAll(dirty);
        }
        seedBoardingAttendanceIfEmpty(plan);
        dedupeBoardingAttendance(plan.getId());
    }

    @Override
    @Transactional
    public OperationPlanItemResponse createPlanItem(UUID planId, CreatePlanItemRequest req, UUID actorAccountId,
            boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getOrThrow(planId);
        requirePlanEditable(plan, actorIsManagerOrAdmin);
        String kind = req.getItemKind() == null ? "" : req.getItemKind().trim().toUpperCase();
        if (!KIND_ATTENDANCE.equals(kind)) {
            throw new AppException("OPPLAN_ITEM_KIND_INVALID",
                    "itemKind must be ATTENDANCE", HttpStatus.BAD_REQUEST);
        }
        if (KIND_ATTENDANCE.equals(kind) && Boolean.TRUE.equals(req.getRequired())) {
            throw new AppException("OPPLAN_ITEM_REQUIRED_FORBIDDEN",
                    "Required boarding ATTENDANCE is seeded automatically — add optional in-activity attendance without required=true",
                    HttpStatus.BAD_REQUEST);
        }
        OperationPlanItem item = new OperationPlanItem();
        item.setOperationPlanId(planId);
        item.setItemKind(kind);
        item.setAnchorCheckpointId(req.getAnchorCheckpointId());
        item.setActivityId(req.getActivityId());
        item.setOperationVehicleId(resolveVehicleId(req.getOperationVehicleId(), req.getConfig()));
        item.setRequired(Boolean.TRUE.equals(req.getRequired()));
        item.setTitle(req.getTitle() != null && !req.getTitle().isBlank()
                ? req.getTitle().trim()
                : "Điểm danh");
        item.setPlannedStart(req.getPlannedStart());
        item.setPlannedEnd(req.getPlannedEnd());
        item.setSortOrder(nextPlanItemSortOrder(planId));
        Map<String, Object> config = req.getConfig() != null ? new HashMap<>(req.getConfig()) : new HashMap<>();
        if (KIND_ATTENDANCE.equals(kind)) {
            item.setOperationVehicleId(null);
            config.putIfAbsent("perVehicle", true);
            config.putIfAbsent("legType", "OPTIONAL");
        }
        config.remove("operationVehicleId");
        validatePlanItem(planId, item);
        item.setActiveConfig(writeConfig(config));
        return toPlanItemResponse(operationPlanItemRepository.save(item));
    }

    @Override
    @Transactional
    public OperationPlanItemResponse updatePlanItem(UUID planId, UUID itemId, UpdatePlanItemRequest req,
            UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getOrThrow(planId);
        requirePlanEditable(plan, actorIsManagerOrAdmin);
        OperationPlanItem item = getPlanItemOrThrow(planId, itemId);
        boolean hasSessions = executionService.hasRuntimeSessions(itemId);
        if (req.getTitle() != null && !item.isRequired()) {
            item.setTitle(req.getTitle().trim());
        }
        if (hasSessions && req.getOperationVehicleId() != null
                && !Objects.equals(req.getOperationVehicleId(), item.getOperationVehicleId())) {
            throw new AppException("OPPLAN_ITEM_ALREADY_EXECUTED",
                    "Cannot change the vehicle of an item that already has runtime sessions",
                    HttpStatus.CONFLICT);
        }
        if (!hasSessions && req.getOperationVehicleId() != null) {
            item.setOperationVehicleId(req.getOperationVehicleId());
        }
        item.setPlannedStart(req.getPlannedStart());
        item.setPlannedEnd(req.getPlannedEnd());
        if (req.getConfig() != null) {
            if (item.isRequired() && KIND_ATTENDANCE.equals(item.getItemKind())) {
                Map<String, Object> merged = new HashMap<>(readConfig(item.getActiveConfig()));
                merged.putAll(req.getConfig());
                merged.put("perVehicle", true);
                // Do NOT force legType here — required ATTENDANCE items are BOARDING ("Điểm danh
                // lên xe") AND ALIGHTING/HEADCOUNT ("Kiểm soát sĩ số xuống xe"), and `merged`
                // already carries whatever legType the item was seeded with (read from its current
                // config above). Forcing "BOARDING" unconditionally used to silently flip an
                // ALIGHTING item's legType to BOARDING on any edit that touched its config (e.g.
                // rescheduling its time) — the item then looked un-seeded to
                // seedBoardingAttendanceIfEmpty's anchorsWithAlightingHeadcount check, which
                // created a second, duplicate ALIGHTING item at the same checkpoint. Reported
                // 2026-08-26. A caller that explicitly wants to change legType still can — it's in
                // req.getConfig() and applied via putAll above.
                item.setActiveConfig(writeConfig(merged));
            } else {
                Map<String, Object> normalized = new HashMap<>(req.getConfig());
                normalized.remove("operationVehicleId");
                item.setActiveConfig(writeConfig(normalized));
            }
        }
        validatePlanItem(planId, item);
        return toPlanItemResponse(operationPlanItemRepository.save(item));
    }

    @Override
    @Transactional
    public void deletePlanItem(UUID planId, UUID itemId, UUID actorAccountId, boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getOrThrow(planId);
        requirePlanEditable(plan, actorIsManagerOrAdmin);
        OperationPlanItem item = getPlanItemOrThrow(planId, itemId);
        if (item.isRequired()) {
            throw new AppException("OPPLAN_ITEM_REQUIRED",
                    "Required boarding ATTENDANCE items cannot be deleted", HttpStatus.CONFLICT);
        }
        if (executionService.hasRuntimeSessions(itemId)) {
            throw new AppException("OPPLAN_ITEM_ALREADY_EXECUTED",
                    "Cannot delete an item that already has runtime sessions",
                    HttpStatus.CONFLICT);
        }
        operationPlanItemRepository.delete(item);
    }

    private void requirePlanEditable(OperationPlan plan, boolean actorIsManagerOrAdmin) {
        if (LOCKED_STATUSES.contains(plan.getStatus()) && !actorIsManagerOrAdmin) {
            throw new AppException("OPPLAN_LOCKED_CHANGE_FORBIDDEN",
                    "Operation plan is locked — only a Tour Manager/Admin may change it now (BR-36)",
                    HttpStatus.CONFLICT);
        }
    }

    private OperationPlanItem getPlanItemOrThrow(UUID planId, UUID itemId) {
        OperationPlanItem item = operationPlanItemRepository.findById(itemId)
                .orElseThrow(() -> new AppException("OPPLAN_ITEM_NOT_FOUND",
                        "Operation plan item not found", HttpStatus.NOT_FOUND));
        if (!item.getOperationPlanId().equals(planId)) {
            throw new AppException("OPPLAN_ITEM_NOT_FOUND",
                    "Operation plan item does not belong to this plan", HttpStatus.NOT_FOUND);
        }
        return item;
    }

    private void validatePlanItem(UUID planId, OperationPlanItem item) {
        if (item.getPlannedStart() != null && item.getPlannedEnd() != null
                && !item.getPlannedEnd().isAfter(item.getPlannedStart())) {
            throw new AppException("OPPLAN_ITEM_TIME_INVALID",
                    "plannedEnd must be after plannedStart", HttpStatus.BAD_REQUEST);
        }
        if (item.getAnchorCheckpointId() == null) {
            throw new AppException("OPPLAN_ITEM_CHECKPOINT_REQUIRED",
                    "anchorCheckpointId is required", HttpStatus.BAD_REQUEST);
        }
        OperationCheckpoint checkpoint = operationCheckpointRepository.findById(item.getAnchorCheckpointId())
                .orElseThrow(() -> new AppException("OPPLAN_ITEM_CHECKPOINT_INVALID",
                        "Checkpoint not found", HttpStatus.BAD_REQUEST));
        if (!planId.equals(checkpoint.getOperationPlanId())) {
            throw new AppException("OPPLAN_ITEM_CHECKPOINT_INVALID",
                    "Checkpoint does not belong to this operation plan", HttpStatus.BAD_REQUEST);
        }
        if (item.getActivityId() != null && !item.getActivityId().equals(checkpoint.getActivityId())) {
            throw new AppException("OPPLAN_ITEM_ACTIVITY_INVALID",
                    "Activity does not match the anchor checkpoint", HttpStatus.BAD_REQUEST);
        }
    }

    private UUID resolveVehicleId(UUID typedVehicleId, Map<String, Object> config) {
        if (typedVehicleId != null) {
            return typedVehicleId;
        }
        Object legacy = config == null ? null : config.get("operationVehicleId");
        if (legacy == null || legacy.toString().isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(legacy.toString());
        } catch (IllegalArgumentException exception) {
            throw new AppException("OPPLAN_ITEM_VEHICLE_INVALID",
                    "operationVehicleId must be a UUID", HttpStatus.BAD_REQUEST);
        }
    }

    private int nextPlanItemSortOrder(UUID planId) {
        return operationPlanItemRepository.findByOperationPlanIdOrderBySortOrderAsc(planId).stream()
                .mapToInt(OperationPlanItem::getSortOrder)
                .max()
                .orElse(-1) + 1;
    }

    /**
     * Seed các bước an toàn bắt buộc: điểm danh lên xe (BOARDING) ở mỗi chân chuyển điểm
     * (trừ đoạn cuối DROPOFF), kiểm soát sĩ số xuống xe (ALIGHTING/HEADCOUNT) tại DROPOFF,
     * và kiểm soát sĩ số thực tế (HS+GV+PH, ảnh giấy ký HDV/GV) tại PICKUP để tính tiền.
     * Idempotent theo từng anchor checkpoint.
     */
    private void seedBoardingAttendanceIfEmpty(OperationPlan plan) {
        List<OperationCheckpoint> checkpoints = operationCheckpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        if (checkpoints.isEmpty()) {
            return;
        }
        Map<UUID, ActivityMeta> meta = loadActivityMeta(checkpoints);
        List<OperationPlanItem> allItems = operationPlanItemRepository
                .findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        List<OperationPlanItem> attendanceItems = allItems.stream()
                .filter(item -> KIND_ATTENDANCE.equals(item.getItemKind()))
                .toList();
        Set<UUID> anchorsWithAttendance = attendanceItems.stream()
                .map(OperationPlanItem::getAnchorCheckpointId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<UUID> anchorsWithAlightingHeadcount = attendanceItems.stream()
                .filter(item -> "ALIGHTING".equals(readConfig(item.getActiveConfig()).get("legType")))
                .map(OperationPlanItem::getAnchorCheckpointId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<OperationPlanItem> toSave = new ArrayList<>();
        // Backfill old plans: restore the original boarding item then create the separate required
        // inspection activity.  The UI orders inspection before boarding at the same checkpoint.
        checkpoints.stream()
                .filter(cp -> "PICKUP".equalsIgnoreCase(cp.getKind()))
                .findFirst()
                .ifPresent(pickup -> {
                    attendanceItems.stream()
                        .filter(item -> pickup.getId().equals(item.getAnchorCheckpointId()))
                        .filter(OperationPlanItem::isRequired)
                        .findFirst()
                        .ifPresent(item -> {
                            Map<String, Object> config = new HashMap<>(readConfig(item.getActiveConfig()));
                            if (config.remove("vehicleInspectionRequired") != null
                                    || config.remove("vehicleInspectionItems") != null) {
                                item.setActiveConfig(writeConfig(config));
                                if (item.getTitle().startsWith("Giáo viên kiểm tra xe")) {
                                    item.setTitle("Điểm danh lên xe — đón tại trường");
                                }
                                toSave.add(item);
                            }
                        });
                    List<OperationPlanItem> pickupInspections = allItems.stream()
                            .filter(item -> KIND_VEHICLE_INSPECTION.equals(item.getItemKind()))
                            .filter(item -> pickup.getId().equals(item.getAnchorCheckpointId()))
                            .toList();
                    if (pickupInspections.isEmpty()) {
                        OperationPlanItem inspection = new OperationPlanItem();
                        inspection.setOperationPlanId(plan.getId());
                        inspection.setItemKind(KIND_VEHICLE_INSPECTION);
                        inspection.setAnchorCheckpointId(pickup.getId());
                        // Gate mở điểm danh PICKUP: AttendanceSessionService.ensureRequiredVehicleInspectionConfirmed
                        inspection.setRequired(true);
                        inspection.setTitle("Giáo viên kiểm tra tình trạng xe");
                        inspection.setPlannedStart(pickup.getPlannedStart());
                        inspection.setSortOrder(-1);
                        inspection.setVehicleInspectionConfig(writeConfig(Map.of(
                                "perVehicle", true,
                                "actorRole", "TEACHER",
                                "guideVisibility", "WAIT_ONLY",
                                "checklist", List.of("camera", "antiForgetAlarm", "seatBelts", "vehicleManager", "safeCapacity"))));
                        toSave.add(inspection);
                    } else {
                        // Các plan cũ từng seed item này là optional. Chuẩn hóa lại ngay khi
                        // load/seed plan để gate mở điểm danh PICKUP không bị bỏ qua.
                        pickupInspections.stream()
                                .filter(item -> !item.isRequired())
                                .forEach(item -> {
                                    item.setRequired(true);
                                    toSave.add(item);
                                });
                    }
                });
        int order = nextPlanItemSortOrder(plan.getId());
        int i = 0;
        while (i < checkpoints.size()) {
            String placeKey = placeKey(checkpoints.get(i), meta);
            int j = i;
            while (j + 1 < checkpoints.size()
                    && placeKey(checkpoints.get(j + 1), meta).equals(placeKey)) {
                j++;
            }
            boolean isDropoff = "DROPOFF".equalsIgnoreCase(checkpoints.get(i).getKind());
            boolean hasNextPlace = j + 1 < checkpoints.size();
            if (!isDropoff && hasNextPlace) {
                OperationCheckpoint anchor = checkpoints.get(j);
                if (!anchorsWithAttendance.contains(anchor.getId())) {
                    OperationPlanItem item = new OperationPlanItem();
                    item.setOperationPlanId(plan.getId());
                    item.setItemKind(KIND_ATTENDANCE);
                    item.setAnchorCheckpointId(anchor.getId());
                    item.setActivityId(anchor.getActivityId());
                    item.setRequired(true);
                    item.setTitle(boardingTitle(anchor, meta));
                    item.setPlannedStart(anchor.getPlannedStart());
                    item.setSortOrder(order++);
                    Map<String, Object> boardingConfig = new HashMap<>();
                    boardingConfig.put("perVehicle", true);
                    boardingConfig.put("legType", "BOARDING");
                    boardingConfig.put("attendanceMode", "BOARDING");
                    item.setAttendanceConfig(writeConfig(boardingConfig));
                    toSave.add(item);
                    anchorsWithAttendance.add(anchor.getId());
                }
            }
            i = j + 1;
        }

        // ALIGHTING/HEADCOUNT chỉ tại DROPOFF (trả học sinh tại trường), không seed ở điểm giữa tuyến.
        for (OperationCheckpoint arrival : checkpoints) {
            if (!"DROPOFF".equalsIgnoreCase(arrival.getKind())) {
                continue;
            }
            if (anchorsWithAlightingHeadcount.contains(arrival.getId())) {
                continue;
            }
            OperationPlanItem item = new OperationPlanItem();
            item.setOperationPlanId(plan.getId());
            item.setItemKind(KIND_ATTENDANCE);
            item.setAnchorCheckpointId(arrival.getId());
            item.setActivityId(arrival.getActivityId());
            item.setRequired(true);
            item.setTitle("Kiểm soát sĩ số xuống xe");
            item.setPlannedStart(arrival.getPlannedStart());
            item.setSortOrder(order++);
            item.setAttendanceConfig(writeConfig(Map.of(
                    "perVehicle", true,
                    "legType", "ALIGHTING",
                    "attendanceMode", "HEADCOUNT",
                    "faceRecognitionRequired", false)));
            toSave.add(item);
            anchorsWithAlightingHeadcount.add(arrival.getId());
        }

        OperationCheckpoint pickup = checkpoints.stream()
                .filter(cp -> "PICKUP".equalsIgnoreCase(cp.getKind()))
                .findFirst()
                .orElse(null);
        if (pickup != null) {
            boolean exists = allItems.stream().anyMatch(item ->
                    KIND_ACTUAL_HEADCOUNT.equals(item.getItemKind())
                            && pickup.getId().equals(item.getAnchorCheckpointId()))
                    || toSave.stream().anyMatch(item ->
                    KIND_ACTUAL_HEADCOUNT.equals(item.getItemKind())
                            && pickup.getId().equals(item.getAnchorCheckpointId()));
            if (!exists) {
                OperationPlanItem item = new OperationPlanItem();
                item.setOperationPlanId(plan.getId());
                item.setItemKind(KIND_ACTUAL_HEADCOUNT);
                item.setAnchorCheckpointId(pickup.getId());
                item.setRequired(true);
                item.setTitle("Kiểm soát sĩ số thực tế (tính tiền)");
                item.setPlannedStart(pickup.getPlannedStart());
                item.setSortOrder(order);
                item.setActualHeadcountConfig(writeConfig(Map.of(
                        "perVehicle", true,
                        "actorRole", "TOUR_GUIDE",
                        "purpose", "BILLING",
                        "includeStudents", true,
                        "includeTeachers", true,
                        "includeParents", true,
                        "requiresSignedPhoto", true)));
                toSave.add(item);
            }
        }
        if (!toSave.isEmpty()) {
            operationPlanItemRepository.saveAll(toSave);
        }
    }

    /** Xoá ATTENDANCE trùng cùng anchor (race seed). Giữ bản tạo sớm nhất — bulk SQL, không đụng persistence context. */
    private void dedupeBoardingAttendance(UUID planId) {
        operationPlanItemRepository.deleteDuplicateBoardingAttendance(planId);
    }

    /**
     * Xoá checkpoint trùng sort_order (race seed). Repoint plan-item rồi xoá bản trùng — bulk SQL.
     */
    private void dedupeCheckpointsBySortOrder(UUID planId) {
        operationPlanItemRepository.repointItemsFromDuplicateCheckpoints(planId);
        operationCheckpointRepository.deleteDuplicateCheckpointsBySortOrder(planId);
    }

    private static String placeKey(OperationCheckpoint cp, Map<UUID, ActivityMeta> meta) {
        if ("PICKUP".equalsIgnoreCase(cp.getKind())) {
            return "__PICKUP__";
        }
        if ("DROPOFF".equalsIgnoreCase(cp.getKind())) {
            return "__DROPOFF__";
        }
        UUID destId = resolveDestinationId(cp, meta);
        if (destId != null) {
            return "DESTID:" + destId;
        }
        ActivityMeta m = cp.getActivityId() != null ? meta.get(cp.getActivityId()) : null;
        if (m != null && m.destinationName() != null && !m.destinationName().isBlank()) {
            return "DEST:" + m.destinationName();
        }
        if (cp.getActivityId() != null) {
            return "ACT:" + cp.getActivityId();
        }
        return "CP:" + cp.getId();
    }

    private String boardingTitle(OperationCheckpoint anchor, Map<UUID, ActivityMeta> meta) {
        if ("PICKUP".equalsIgnoreCase(anchor.getKind())) {
            return "Điểm danh lên xe — đón tại trường";
        }
        ActivityMeta m = anchor.getActivityId() != null ? meta.get(anchor.getActivityId()) : null;
        String dest = m != null && m.destinationName() != null ? m.destinationName() : null;
        if (dest == null && anchor.getDestinationId() != null) {
            dest = destinationRepository.findById(anchor.getDestinationId())
                    .map(Destination::getName)
                    .orElse(null);
        }
        if (dest == null) {
            dest = anchor.getName();
        }
        return "Điểm danh lên xe rời " + dest;
    }

    private void requireLeadOrManager(OperationPlan plan, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin) {
        boolean isLead = actorOperatorProfileId != null
                && actorOperatorProfileId.equals(plan.getLeadOperatorStaffProfileId());
        if (!isLead && !actorIsManagerOrAdmin) {
            throw new AppException("OPPLAN_NOT_LEAD",
                    "Only the plan's lead operator or a Tour Manager/Admin may perform this action",
                    HttpStatus.FORBIDDEN);
        }
    }

    private OperationPlan getOrThrow(UUID planId) {
        return operationPlanRepository.findById(planId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found", HttpStatus.NOT_FOUND));
    }

    private OperationPlanDetailResponse toDetail(OperationPlan plan) {
        List<OperationCheckpoint> checkpointEntities = operationCheckpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        Map<UUID, ActivityMeta> activityMeta = loadActivityMeta(checkpointEntities);
        Map<UUID, String> destinationNames = loadDestinationNames(checkpointEntities, activityMeta);
        List<OperationCheckpointResponse> checkpoints = checkpointEntities.stream()
                .map(cp -> toCheckpointResponse(cp, activityMeta, destinationNames))
                .toList();
        List<OperationVehicleResponse> vehicles = operationVehicleRepository
                .findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())
                .stream()
                .map(this::toVehicleResponse)
                .toList();
        List<OperationPrepTaskResponse> prepTasks = plan.getPrepTasks().stream()
                .sorted(java.util.Comparator.comparing(OperationPrepTaskItem::getCreatedAt))
                .map(t -> new OperationPrepTaskResponse(t.getId(), t.getTitle(), t.getDescription(),
                        t.getNote(), t.getCategory(), t.getQuantity(), t.getStatus(), t.getSource(),
                        t.isImportant(), t.getDueOffsetDays()))
                .toList();
        List<OperationPlanItemResponse> planItems = operationPlanItemRepository
                .findByOperationPlanIdOrderBySortOrderAsc(plan.getId())
                .stream()
                .map(this::toPlanItemResponse)
                .toList();
        Booking booking = bookingRepository.findById(plan.getBookingId()).orElse(null);
        String schoolName = booking != null && booking.getSchoolId() != null
                ? schoolRepository.findById(booking.getSchoolId()).map(School::getName).orElse(null)
                : null;
        String tourName = booking != null && booking.getTourPackageId() != null
                ? tourPackageRepository.findById(booking.getTourPackageId()).map(TourPackage::getName).orElse(null)
                : null;
        Integer expectedStudentCount = booking != null ? booking.getExpectedStudentCount() : null;
        Integer expectedTeacherCount = booking != null ? booking.getExpectedTeacherCount() : null;
        Integer expectedParentCount = booking != null ? booking.getExpectedParentCount() : null;
        long activeStudentCount = bookingRosterStudentRepository
                .countByOperationPlan_IdAndRosterStatus(plan.getId(), RosterStatus.ACTIVE);

        return new OperationPlanDetailResponse(
                plan.getId(), plan.getBookingId(), plan.getBookingVersionId(),
                plan.getStatus().name(), plan.getPlannedDate(),
                plan.getLeadOperatorStaffProfileId(), plan.getRosterLockedAt(),
                plan.getSchoolRosterConfirmedAt(),
                plan.getSchoolRosterConfirmationChannel(),
                plan.getSchoolRosterConfirmationNote(),
                schoolName, tourName, expectedStudentCount, expectedTeacherCount, expectedParentCount,
                Math.toIntExact(activeStudentCount),
                checkpoints, vehicles, prepTasks, planItems);
    }

    private OperationPlanItemResponse toPlanItemResponse(OperationPlanItem item) {
        Map<String, Object> attendance = readConfig(item.getAttendanceConfig());
        Map<String, Object> livestream = readConfig(item.getLivestreamConfig());
        Map<String, Object> vehicleInspection = vehicleInspectionService.enrichConfig(
                readConfig(item.getVehicleInspectionConfig()));
        Map<String, Object> actualHeadcount = actualHeadcountService.enrichConfig(
                readConfig(item.getActualHeadcountConfig()));
        Map<String, Object> active = KIND_ACTUAL_HEADCOUNT.equals(item.getItemKind())
                ? actualHeadcount
                : readConfig(item.getActiveConfig());
        return new OperationPlanItemResponse(
                item.getId(),
                item.getItemKind(),
                item.getAnchorCheckpointId(),
                item.getActivityId(),
                item.getOperationVehicleId(),
                item.isRequired(),
                item.getTitle(),
                item.getPlannedStart(),
                item.getPlannedEnd(),
                item.getSortOrder(),
                active,
                attendance,
                livestream,
                vehicleInspection,
                actualHeadcount,
                executionService.summarize(item));
    }

    private Map<String, Object> readConfig(String raw) {
        if (raw == null || raw.isBlank()) {
            return Map.of();
        }
        try {
            return JSON.readValue(raw, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String writeConfig(Map<String, Object> config) {
        try {
            return JSON.writeValueAsString(config != null ? config : Map.of());
        } catch (Exception e) {
            return "{}";
        }
    }

    private record ActivityMeta(String activityName, String destinationName, UUID destinationId) {
    }

    private Map<UUID, ActivityMeta> loadActivityMeta(List<OperationCheckpoint> checkpoints) {
        Set<UUID> activityIds = checkpoints.stream()
                .map(OperationCheckpoint::getActivityId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (activityIds.isEmpty()) {
            return Map.of();
        }
        return activityRepository.findAllById(activityIds).stream()
                .collect(Collectors.toMap(Activity::getId, a -> new ActivityMeta(
                        a.getName(),
                        a.getDestination() != null ? a.getDestination().getName() : null,
                        a.getDestination() != null ? a.getDestination().getId() : null)));
    }

    private Map<UUID, String> loadDestinationNames(
            List<OperationCheckpoint> checkpoints, Map<UUID, ActivityMeta> activityMeta) {
        Set<UUID> ids = new java.util.HashSet<>();
        for (OperationCheckpoint cp : checkpoints) {
            UUID destId = resolveDestinationId(cp, activityMeta);
            if (destId != null) {
                ids.add(destId);
            }
        }
        if (ids.isEmpty()) {
            return Map.of();
        }
        return destinationRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Destination::getId, Destination::getName, (a, b) -> a));
    }

    private OperationCheckpointResponse toCheckpointResponse(
            OperationCheckpoint saved,
            Map<UUID, ActivityMeta> activityMeta,
            Map<UUID, String> destinationNames) {
        ActivityMeta meta = saved.getActivityId() != null ? activityMeta.get(saved.getActivityId()) : null;
        UUID destinationId = resolveDestinationId(saved, activityMeta);
        String destinationName = meta != null ? meta.destinationName() : null;
        if (destinationName == null && destinationId != null) {
            destinationName = destinationNames.get(destinationId);
        }
        return new OperationCheckpointResponse(
                saved.getId(), saved.getSortOrder(), saved.getKind(),
                saved.getActivityId(), saved.getName(), saved.getDescription(), saved.getPlannedStart(),
                saved.getLatitude(), saved.getLongitude(),
                saved.getMealAllergyConfirmedAt(),
                meta != null ? meta.activityName() : null,
                destinationName,
                destinationId);
    }

    private OperationVehicleResponse toVehicleResponse(OperationVehicle v) {
        int studentCount = (int) operationVehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(v.getId());
        String guideName = v.getTourGuideProfileId() == null ? null : tourGuideProfileRepository
                .findById(v.getTourGuideProfileId())
                .map(p -> p.getAccount().getFullName())
                .orElse(null);
        return new OperationVehicleResponse(v.getId(), v.getVehicleType(), v.getSeatCapacity(),
                v.getPlateNumber(), v.getDriverName(), v.getDriverPhone(), v.getTourGuideProfileId(), guideName,
                v.getExternalLabel(), studentCount, v.getCreatedAt(), v.getUpdatedAt());
    }
}
