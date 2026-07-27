package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionVehicle;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.operationplan.dto.AssignLeadRequest;
import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanSummaryResponse;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-OPPLAN-TDD-002. Group A (§Nhóm A — seed, TC-101..104) + Group C
 * (§Nhóm C — self-claim, TC-121..124) + TC-113 (OPPLAN_NOT_LEAD, qua submitForReview) sống ở đây;
 * state machine thuần (TC-111/112/114) ở OperationPlanStateMachineImplTest; READY validator
 * (TC-141..146) ở OperationPlanReadyValidatorTest; xe/xếp học sinh + BR-36 (TC-131..133, TC-115)
 * ở OperationVehicleServiceImplTest.
 */
@ExtendWith(MockitoExtension.class)
class OperationPlanServiceImplTest {

    @Mock
    private OperationPlanRepository operationPlanRepository;
    @Mock
    private OperationCheckpointRepository operationCheckpointRepository;
    @Mock
    private OperationVehicleRepository operationVehicleRepository;
    @Mock
    private OperationVehicleRosterRepository operationVehicleRosterRepository;
    @Mock
    private OperationPlanItemRepository operationPlanItemRepository;
    @Mock
    private BookingRosterStudentRepository bookingRosterStudentRepository;
    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock
    private BookingVersionRepository bookingVersionRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private SchoolRepository schoolRepository;
    @Mock
    private ActivityRepository activityRepository;
    @Mock
    private OperationPlanStateMachine stateMachine;
    @Mock
    private OperationPlanReadyValidator readyValidator;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private OperationPlanService operationPlanService;

    @BeforeEach
    void setUp() {
        operationPlanService = new OperationPlanServiceImpl(operationPlanRepository,
                operationCheckpointRepository, operationVehicleRepository, operationVehicleRosterRepository,
                operationPlanItemRepository, bookingRosterStudentRepository, tourGuideProfileRepository,
                bookingVersionRepository, bookingRepository, schoolRepository, activityRepository, stateMachine,
                readyValidator, eventPublisher);
        // findAll-style lists mặc định rỗng cho toDetail() — test nào cần dữ liệu cụ thể tự stub đè.
        // prepTasks không cần stub — mặc định rỗng ngay từ field initializer của OperationPlan.
        lenient().when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(any()))
                .thenReturn(List.of());
        lenient().when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(any()))
                .thenReturn(List.of());
        lenient().when(operationPlanItemRepository.findByOperationPlanIdOrderBySortOrderAsc(any()))
                .thenReturn(List.of());
        lenient().when(operationPlanItemRepository.existsByOperationPlanIdAndItemKind(any(), any()))
                .thenReturn(false);
    }

    private BookingItineraryItem item(ActivityKind kind, String title, UUID activityId, Instant start) {
        BookingItineraryItem it = new BookingItineraryItem();
        it.setId(UUID.randomUUID());
        it.setKind(kind);
        it.setTitle(title);
        it.setActivityId(activityId);
        it.setStartDatetime(start);
        return it;
    }

    private OperationPlan makePlan(OperationPlanStatus status, UUID leadOperatorStaffProfileId) {
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setBookingId(UUID.randomUUID());
        plan.setStatus(status);
        plan.setLeadOperatorStaffProfileId(leadOperatorStaffProfileId);
        return plan;
    }

    // ===== Nhóm A — Seed (EDS-002 §4) =====

    // OPPLAN-TC-101
    @Test
    void ensureForConfirmedBooking_seedsCheckpointsFromItineraryInOrder() {
        UUID bookingId = UUID.randomUUID();
        UUID bookingVersionId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setBookingId(bookingId);
        plan.setBookingVersionId(bookingVersionId);
        plan.setStatus(OperationPlanStatus.PENDING_PLANNING);
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));
        when(operationCheckpointRepository.existsByOperationPlanId(plan.getId())).thenReturn(false);
        when(operationVehicleRepository.existsByOperationPlanId(plan.getId())).thenReturn(true);

        BookingItineraryItem pickup = item(ActivityKind.PICKUP, null, null, Instant.parse("2026-09-01T00:00:00Z"));
        BookingItineraryItem museum = item(ActivityKind.NORMAL, null, activityId, Instant.parse("2026-09-01T02:00:00Z"));
        BookingItineraryItem dropoff = item(ActivityKind.DROPOFF, null, null, Instant.parse("2026-09-01T09:00:00Z"));
        BookingVersion version = new BookingVersion();
        version.setId(bookingVersionId);
        version.setItineraryItems(List.of(pickup, museum, dropoff));
        when(bookingVersionRepository.findById(bookingVersionId)).thenReturn(Optional.of(version));

        Activity activity = new Activity();
        activity.setId(activityId);
        activity.setName("Bảo tàng Dân tộc học Việt Nam");
        when(activityRepository.findAllById(any())).thenReturn(List.of(activity));
        when(operationCheckpointRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        operationPlanService.ensureForConfirmedBooking(bookingId, bookingVersionId);

        ArgumentCaptor<OperationCheckpoint> captor = ArgumentCaptor.forClass(OperationCheckpoint.class);
        verify(operationCheckpointRepository, times(3)).save(captor.capture());
        List<OperationCheckpoint> saved = captor.getAllValues();
        assertThat(saved).extracting(OperationCheckpoint::getSortOrder).containsExactly(0, 1, 2);
        assertThat(saved.get(0).getKind()).isEqualTo("PICKUP");
        assertThat(saved.get(0).getActivityId()).isNull();
        assertThat(saved.get(0).getName()).isEqualTo("Đón học sinh tại trường");
        assertThat(saved.get(2).getKind()).isEqualTo("DROPOFF");
        assertThat(saved.get(2).getActivityId()).isNull();
    }

    // OPPLAN-TC-102
    @Test
    void ensureForConfirmedBooking_seedsVehiclesFromBookingVersionVehiclesByQuantity() {
        UUID bookingId = UUID.randomUUID();
        UUID bookingVersionId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setBookingId(bookingId);
        plan.setBookingVersionId(bookingVersionId);
        plan.setStatus(OperationPlanStatus.PENDING_PLANNING);
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));
        when(operationCheckpointRepository.existsByOperationPlanId(plan.getId())).thenReturn(true);
        when(operationVehicleRepository.existsByOperationPlanId(plan.getId())).thenReturn(false);

        BookingVersionVehicle line = new BookingVersionVehicle();
        line.setId(UUID.randomUUID());
        line.setVehicleType("Xe 45 chỗ");
        line.setQuantity(2);
        BookingVersion version = new BookingVersion();
        version.setId(bookingVersionId);
        version.setVehicles(List.of(line));
        when(bookingVersionRepository.findById(bookingVersionId)).thenReturn(Optional.of(version));
        when(operationVehicleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        operationPlanService.ensureForConfirmedBooking(bookingId, bookingVersionId);

        ArgumentCaptor<OperationVehicle> captor = ArgumentCaptor.forClass(OperationVehicle.class);
        verify(operationVehicleRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(v -> {
            assertThat(v.getVehicleType()).isEqualTo("Xe 45 chỗ");
            assertThat(v.getPlateNumber()).isNull();
            assertThat(v.getDriverName()).isNull();
        });
    }

    // OPPLAN-TC-103
    @Test
    void ensureForConfirmedBooking_seedsPlannedDateFromBookingDesiredTourDate() {
        UUID bookingId = UUID.randomUUID();
        LocalDate desired = LocalDate.of(2026, 9, 1);
        Booking booking = new Booking();
        booking.setId(bookingId);
        booking.setDesiredTourDate(desired);
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.empty());
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        OperationPlan result = operationPlanService.ensureForConfirmedBooking(bookingId, null);

        assertThat(result.getPlannedDate()).isEqualTo(desired);
    }

    // OPPLAN-TC-104
    @Test
    void ensureForConfirmedBooking_idempotent_doesNotReseedCheckpointsOrVehicles() {
        UUID bookingId = UUID.randomUUID();
        UUID bookingVersionId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setStatus(OperationPlanStatus.PLANNING);
        when(operationPlanRepository.findByBookingId(bookingId)).thenReturn(Optional.of(plan));
        when(operationCheckpointRepository.existsByOperationPlanId(plan.getId())).thenReturn(true);
        when(operationVehicleRepository.existsByOperationPlanId(plan.getId())).thenReturn(true);

        operationPlanService.ensureForConfirmedBooking(bookingId, bookingVersionId);

        verify(bookingVersionRepository, never()).findById(any());
        verify(operationCheckpointRepository, never()).save(any());
        verify(operationVehicleRepository, never()).save(any());
    }

    @Test
    void getDetail_whenMissing_throwsNotFound() {
        UUID planId = UUID.randomUUID();
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> operationPlanService.getDetail(planId));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_NOT_FOUND");
    }

    @Test
    void getDetail_mapsPlanAndCheckpoints() {
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setBookingId(UUID.randomUUID());
        plan.setStatus(OperationPlanStatus.PENDING_PLANNING);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        OperationCheckpoint cp = new OperationCheckpoint();
        cp.setId(UUID.randomUUID());
        cp.setSortOrder(0);
        cp.setKind("PICKUP");
        cp.setName("Đón học sinh tại trường");
        when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenReturn(List.of(cp));

        OperationPlanDetailResponse res = operationPlanService.getDetail(plan.getId());

        assertThat(res.status()).isEqualTo("PENDING_PLANNING");
        assertThat(res.checkpoints()).hasSize(1);
        assertThat(res.checkpoints().get(0).name()).isEqualTo("Đón học sinh tại trường");
    }

    // ===== Nhóm C — Self-claim (EDS-002 §5, ADR-OPPLAN-operator-self-claim) =====

    // OPPLAN-TC-121
    @Test
    void claim_whenUnclaimed_setsLeadAndTransitionsAndPublishesEvent() {
        OperationPlan plan = makePlan(OperationPlanStatus.PENDING_PLANNING, null);
        UUID operatorProfileId = UUID.randomUUID();
        UUID actorAccountId = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        operationPlanService.claim(plan.getId(), actorAccountId, operatorProfileId);

        assertThat(plan.getLeadOperatorStaffProfileId()).isEqualTo(operatorProfileId);
        verify(stateMachine).transition(plan, OperationPlanTransitionEvent.CLAIM, actorAccountId, null);
        verify(eventPublisher).publishEvent(any(com.ventourkids.management.operationplan.event.OperationPlanEvents.Claimed.class));
    }

    // OPPLAN-TC-122
    @Test
    void claim_whenAlreadyClaimedByAnother_throwsAlreadyClaimed() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, UUID.randomUUID());
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.claim(plan.getId(), UUID.randomUUID(), UUID.randomUUID()));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_ALREADY_CLAIMED");
        verify(stateMachine, never()).transition(any(), any(), any(), any());
    }

    // OPPLAN-TC-123
    @Test
    void assignLead_overridesLeadAndRecordsHistoryWithReason() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, UUID.randomUUID());
        UUID newLead = UUID.randomUUID();
        UUID tmAccountId = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AssignLeadRequest req = new AssignLeadRequest();
        req.setOperatorProfileId(newLead);
        req.setReason("Operator cũ nghỉ phép");
        operationPlanService.assignLead(plan.getId(), req, tmAccountId);

        assertThat(plan.getLeadOperatorStaffProfileId()).isEqualTo(newLead);
        verify(stateMachine).recordLeadReassignment(plan, tmAccountId, "Operator cũ nghỉ phép");
        verify(stateMachine, never()).transition(any(), any(), any(), any());
    }

    // TC-113 — sai role/không phải lead submit → OPPLAN_NOT_LEAD 403 (qua submitForReview)
    @Test
    void submitForReview_whenActorNotLeadNorManager_throwsNotLead() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, lead);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        UUID differentOperator = UUID.randomUUID();
        AppException ex = assertThrows(AppException.class, () -> operationPlanService.submitForReview(
                plan.getId(), UUID.randomUUID(), differentOperator, false));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_NOT_LEAD");
        verify(stateMachine, never()).transition(any(), any(), any(), any());
    }

    @Test
    void submitForReview_whenActorIsLead_transitions() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, lead);
        UUID actorAccountId = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        operationPlanService.submitForReview(plan.getId(), actorAccountId, lead, false);

        verify(stateMachine).transition(plan, OperationPlanTransitionEvent.SUBMIT, actorAccountId, null);
    }

    @Test
    void submitForReview_whenActorIsManagerOrAdmin_bypassesLeadCheck() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, UUID.randomUUID());
        UUID actorAccountId = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        operationPlanService.submitForReview(plan.getId(), actorAccountId, null, true);

        verify(stateMachine).transition(plan, OperationPlanTransitionEvent.SUBMIT, actorAccountId, null);
    }

    // OPPLAN-TC-124
    @Test
    void findQueue_unassignedOnly_queriesLeadIsNull() {
        when(operationPlanRepository.findByStatusAndLeadOperatorStaffProfileIdIsNullOrderByPlannedDateAsc(
                OperationPlanStatus.PENDING_PLANNING)).thenReturn(List.of(makePlan(OperationPlanStatus.PENDING_PLANNING, null)));

        List<OperationPlanSummaryResponse> result = operationPlanService.findQueue(null, true, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).leadOperatorStaffProfileId()).isNull();
        verify(operationPlanRepository).findByStatusAndLeadOperatorStaffProfileIdIsNullOrderByPlannedDateAsc(
                OperationPlanStatus.PENDING_PLANNING);
    }

    @Test
    void findQueue_mine_queriesByLeadOperatorProfileId() {
        UUID mine = UUID.randomUUID();
        when(operationPlanRepository.findByLeadOperatorStaffProfileIdOrderByPlannedDateAsc(mine))
                .thenReturn(List.of(makePlan(OperationPlanStatus.PLANNING, mine)));

        List<OperationPlanSummaryResponse> result = operationPlanService.findQueue(null, false, mine);

        assertThat(result).hasSize(1);
        verify(operationPlanRepository).findByLeadOperatorStaffProfileIdOrderByPlannedDateAsc(mine);
    }

    // ===== lockToReady / checkReady =====

    @Test
    void lockToReady_whenGatesFail_throwsReadyPreconditionFailedAndDoesNotTransition() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.APPROVED, lead);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(readyValidator.check(plan)).thenReturn(new ReadyCheckResponse(false,
                List.of(new com.ventourkids.management.operationplan.dto.ReadyGateResult(
                        "G11-roster", false, "Danh sách chưa chốt")),
                List.of()));

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.lockToReady(plan.getId(), UUID.randomUUID(), lead, false));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_READY_PRECONDITION_FAILED");
        verify(stateMachine, never()).transition(any(), any(), any(), any());
    }

    // OPPLAN-TC-146
    @Test
    void lockToReady_whenAllGatesPass_transitionsAndPublishesReadyEvent() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.APPROVED, lead);
        UUID actorAccountId = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(readyValidator.check(plan)).thenReturn(new ReadyCheckResponse(true, List.of(), List.of()));

        operationPlanService.lockToReady(plan.getId(), actorAccountId, lead, false);

        verify(stateMachine).transition(plan, OperationPlanTransitionEvent.LOCK, actorAccountId, null);
        verify(eventPublisher).publishEvent(any(com.ventourkids.management.operationplan.event.OperationPlanEvents.Ready.class));
    }

    // ===== lockRoster (chốt danh sách) =====

    @Test
    void lockRoster_whenAlreadyLocked_throwsConflict() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, lead);
        plan.setRosterLockedAt(Instant.now());
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.lockRoster(plan.getId(), UUID.randomUUID(), lead, false));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_ROSTER_ALREADY_LOCKED");
        verify(stateMachine, never()).recordRosterLock(any(), any(), any());
    }

    @Test
    void lockRoster_whenRosterEmpty_throwsConflict() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, lead);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(bookingRosterStudentRepository.findByOperationPlan_IdAndRosterStatus(plan.getId(), RosterStatus.ACTIVE))
                .thenReturn(List.of());

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.lockRoster(plan.getId(), UUID.randomUUID(), lead, false));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_ROSTER_EMPTY");
        verify(stateMachine, never()).recordRosterLock(any(), any(), any());
    }

    @Test
    void lockRoster_whenValid_setsTimestampAndRecordsAudit() {
        UUID lead = UUID.randomUUID();
        UUID actorAccountId = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, lead);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRosterStudentRepository.findByOperationPlan_IdAndRosterStatus(plan.getId(), RosterStatus.ACTIVE))
                .thenReturn(List.of(mock(BookingRosterStudent.class)));

        operationPlanService.lockRoster(plan.getId(), actorAccountId, lead, false);

        assertThat(plan.getRosterLockedAt()).isNotNull();
        verify(stateMachine).recordRosterLock(plan, actorAccountId, null);
    }

    @Test
    void checkReady_doesNotMutateStatus() {
        OperationPlan plan = makePlan(OperationPlanStatus.APPROVED, null);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(readyValidator.check(plan)).thenReturn(new ReadyCheckResponse(true, List.of(), List.of()));

        operationPlanService.checkReady(plan.getId());

        verify(operationPlanRepository, never()).save(any());
        verify(stateMachine, never()).transition(any(), any(), any(), any());
    }
}
