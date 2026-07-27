package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.BookingVersionVehicle;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.operationplan.dto.AssignLeadRequest;
import com.ventourkids.management.operationplan.dto.OperationCheckpointResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanSummaryResponse;
import com.ventourkids.management.operationplan.dto.OperationPrepTaskResponse;
import com.ventourkids.management.operationplan.dto.OperationVehicleResponse;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.dto.ReviewDecisionRequest;
import com.ventourkids.management.operationplan.dto.UpdateCheckpointRequest;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskItem;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.event.OperationPlanEvents;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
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

    private final OperationPlanRepository operationPlanRepository;
    private final OperationCheckpointRepository operationCheckpointRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final OperationVehicleRosterRepository operationVehicleRosterRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final BookingVersionRepository bookingVersionRepository;
    private final BookingRepository bookingRepository;
    private final SchoolRepository schoolRepository;
    private final ActivityRepository activityRepository;
    private final OperationPlanStateMachine stateMachine;
    private final OperationPlanReadyValidator readyValidator;
    private final ApplicationEventPublisher eventPublisher;

    public OperationPlanServiceImpl(OperationPlanRepository operationPlanRepository,
            OperationCheckpointRepository operationCheckpointRepository,
            OperationVehicleRepository operationVehicleRepository,
            OperationVehicleRosterRepository operationVehicleRosterRepository,
            BookingRosterStudentRepository bookingRosterStudentRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            BookingVersionRepository bookingVersionRepository,
            BookingRepository bookingRepository,
            SchoolRepository schoolRepository,
            ActivityRepository activityRepository,
            OperationPlanStateMachine stateMachine,
            OperationPlanReadyValidator readyValidator,
            ApplicationEventPublisher eventPublisher) {
        this.operationPlanRepository = operationPlanRepository;
        this.operationCheckpointRepository = operationCheckpointRepository;
        this.operationVehicleRepository = operationVehicleRepository;
        this.operationVehicleRosterRepository = operationVehicleRosterRepository;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.bookingVersionRepository = bookingVersionRepository;
        this.bookingRepository = bookingRepository;
        this.schoolRepository = schoolRepository;
        this.activityRepository = activityRepository;
        this.stateMachine = stateMachine;
        this.readyValidator = readyValidator;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public OperationPlan ensureForConfirmedBooking(UUID bookingId, UUID bookingVersionId) {
        OperationPlan plan = operationPlanRepository.findByBookingId(bookingId)
                .orElseGet(() -> createPlan(bookingId, bookingVersionId));
        seedCheckpointsIfEmpty(plan, bookingVersionId);
        seedVehiclesIfEmpty(plan, bookingVersionId);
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
            // NORMAL item đã có activity → destination luôn có toạ độ sẵn trong catalog (G-COORD
            // khỏi phải tra Map4D lại cho chỗ đã geocode rồi). PICKUP/DROPOFF (trường) và activity
            // chưa có toạ độ vẫn null — operator tự tìm ở tab Lịch trình.
            Activity activity = item.getActivityId() != null ? activitiesById.get(item.getActivityId()) : null;
            if (activity != null && activity.getDestination() != null) {
                cp.setLatitude(activity.getDestination().getLatitude());
                cp.setLongitude(activity.getDestination().getLongitude());
            }
            operationCheckpointRepository.save(cp);
        }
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
        backfillSeedIfEmpty(plan);
        return toDetail(plan);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse getDetailByBooking(UUID bookingId) {
        OperationPlan plan = operationPlanRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new AppException("OPPLAN_NOT_FOUND",
                        "Operation plan not found for booking", HttpStatus.NOT_FOUND));
        backfillSeedIfEmpty(plan);
        return toDetail(plan);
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
        if (!checkpointsEmpty && !vehiclesEmpty) {
            return;
        }
        UUID versionId = plan.getBookingVersionId();
        if (versionId == null) {
            versionId = bookingVersionRepository
                    .findByBooking_IdAndStatus(plan.getBookingId(), BookingVersionStatus.ACCEPTED)
                    .map(BookingVersion::getId)
                    .orElse(null);
            if (versionId != null) {
                plan.setBookingVersionId(versionId);
                operationPlanRepository.save(plan);
            }
        }
        if (versionId == null) {
            return;
        }
        seedCheckpointsIfEmpty(plan, versionId);
        seedVehiclesIfEmpty(plan, versionId);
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

        return plans.stream()
                .map(p -> {
                    Booking booking = bookingsById.get(p.getBookingId());
                    String schoolName = booking != null ? schoolNamesById.get(booking.getSchoolId()) : null;
                    Integer studentCount = booking != null ? booking.getExpectedStudentCount() : null;
                    return new OperationPlanSummaryResponse(p.getId(), p.getBookingId(), p.getStatus().name(),
                            p.getPlannedDate(), p.getLeadOperatorStaffProfileId(), schoolName, studentCount);
                })
                .toList();
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse claim(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId) {
        OperationPlan plan = getOrThrow(planId);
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
        // Override thuần đổi lead, KHÔNG đi qua state machine — đây không phải 1 transition status
        // (ADR-OPPLAN-operator-self-claim §Decision 3), nên ghi history tay với from=to=status hiện
        // tại để vẫn có dấu vết ai đổi lead khi nào (BR-118) mà không cần bảng audit riêng.
        plan.setLeadOperatorStaffProfileId(req.getOperatorProfileId());
        OperationPlan saved = operationPlanRepository.save(plan);
        stateMachine.recordLeadReassignment(saved, tmAccountId, req.getReason());
        return toDetail(saved);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse submitForReview(UUID planId, UUID actorAccountId,
            UUID actorOperatorProfileId, boolean actorIsManagerOrAdmin) {
        OperationPlan plan = getOrThrow(planId);
        requireLeadOrManager(plan, actorOperatorProfileId, actorIsManagerOrAdmin);
        stateMachine.transition(plan, OperationPlanTransitionEvent.SUBMIT, actorAccountId, null);
        return toDetail(operationPlanRepository.save(plan));
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse review(UUID planId, ReviewDecisionRequest req, UUID tmAccountId) {
        OperationPlan plan = getOrThrow(planId);
        OperationPlanTransitionEvent event = Boolean.TRUE.equals(req.getApprove())
                ? OperationPlanTransitionEvent.APPROVE : OperationPlanTransitionEvent.RETURN;
        stateMachine.transition(plan, event, tmAccountId, req.getNote());
        return toDetail(operationPlanRepository.save(plan));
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
        stateMachine.transition(plan, OperationPlanTransitionEvent.LOCK, actorAccountId, null);
        OperationPlan saved = operationPlanRepository.save(plan);
        eventPublisher.publishEvent(new OperationPlanEvents.Ready(saved.getId(), actorAccountId, Instant.now()));
        return toDetail(saved);
    }

    @Override
    @Transactional
    public OperationPlanDetailResponse lockRoster(UUID planId, UUID actorAccountId, UUID actorOperatorProfileId,
            boolean actorIsManagerOrAdmin) {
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
        plan.setRosterLockedAt(Instant.now());
        OperationPlan saved = operationPlanRepository.save(plan);
        stateMachine.recordRosterLock(saved, actorAccountId, null);
        return toDetail(saved);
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
    @Transactional(readOnly = true)
    public ReadyCheckResponse checkReady(UUID planId) {
        return readyValidator.check(getOrThrow(planId));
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
        }
        if (req.getPlannedEnd() != null) {
            cp.setPlannedEnd(req.getPlannedEnd());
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
        return toCheckpointResponse(saved);
    }

    private OperationCheckpointResponse toCheckpointResponse(OperationCheckpoint saved) {
        return new OperationCheckpointResponse(saved.getId(), saved.getSortOrder(), saved.getKind(),
                saved.getActivityId(), saved.getName(), saved.getDescription(), saved.getPlannedStart(),
                saved.getPlannedEnd(), saved.getLatitude(), saved.getLongitude(),
                saved.getMealAllergyConfirmedAt());
    }

    /** OPPLAN_NOT_LEAD nếu actor không phải lead của plan này và cũng không phải TM/Admin. */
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
        List<OperationCheckpointResponse> checkpoints = operationCheckpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(plan.getId())
                .stream()
                .map(this::toCheckpointResponse)
                .toList();
        List<OperationVehicleResponse> vehicles = operationVehicleRepository
                .findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())
                .stream()
                .map(this::toVehicleResponse)
                .toList();
        List<OperationPrepTaskResponse> prepTasks = plan.getPrepTasks().stream()
                .sorted(java.util.Comparator.comparing(OperationPrepTaskItem::getCreatedAt))
                .map(t -> new OperationPrepTaskResponse(t.getId(), t.getTitle(), t.getDescription(),
                        t.getCategory(), t.getQuantity(), t.getStatus(), t.getSource(), t.isImportant(),
                        t.getDueOffsetDays()))
                .toList();
        return new OperationPlanDetailResponse(
                plan.getId(), plan.getBookingId(), plan.getBookingVersionId(),
                plan.getStatus().name(), plan.getPlannedDate(),
                plan.getLeadOperatorStaffProfileId(), plan.getRosterLockedAt(),
                checkpoints, vehicles, prepTasks);
    }

    private OperationVehicleResponse toVehicleResponse(OperationVehicle v) {
        int studentCount = (int) operationVehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(v.getId());
        String guideName = v.getTourGuideProfileId() == null ? null : tourGuideProfileRepository
                .findById(v.getTourGuideProfileId())
                .map(p -> p.getAccount().getFullName())
                .orElse(null);
        return new OperationVehicleResponse(v.getId(), v.getVehicleType(), v.getVehicleId(), v.getSeatCapacity(),
                v.getPlateNumber(), v.getDriverName(), v.getDriverPhone(), v.getTourGuideProfileId(), guideName,
                v.getTrackerDeviceCode(), studentCount, v.getCreatedAt(), v.getUpdatedAt());
    }
}
