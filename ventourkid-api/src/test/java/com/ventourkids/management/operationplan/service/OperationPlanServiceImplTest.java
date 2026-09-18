package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingChannel;
import com.ventourkids.features.booking.entity.BookingItineraryItem;
import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import com.ventourkids.features.booking.entity.BookingVersionVehicle;
import com.ventourkids.features.booking.repository.BookingRepository;
import com.ventourkids.features.booking.repository.BookingVersionRepository;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.repository.SchoolRepository;
import com.ventourkids.features.identity.repository.SchoolRepresentativeProfileRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.attendance.service.ActualHeadcountService;
import com.ventourkids.features.attendance.service.VehicleInspectionService;
import com.ventourkids.features.incident.service.IncidentService;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.service.RosterAuthorizationService;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.entity.ActivityKind;
import com.ventourkids.management.activity.entity.ActivityStatus;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.destination.entity.Destination;
import com.ventourkids.management.destination.repository.DestinationRepository;
import com.ventourkids.management.tourcatalog.repository.TourPackageRepository;
import com.ventourkids.management.operationplan.dto.AssignLeadRequest;
import com.ventourkids.management.operationplan.dto.CreateCheckpointRequest;
import com.ventourkids.management.operationplan.dto.LockRosterRequest;
import com.ventourkids.management.operationplan.dto.OperationCheckpointResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanDetailResponse;
import com.ventourkids.management.operationplan.dto.OperationPlanSummaryResponse;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.dto.UpdatePlanItemRequest;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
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
    private SchoolRepresentativeProfileRepository schoolRepresentativeProfileRepository;
    @Mock
    private ActivityRepository activityRepository;
    @Mock
    private DestinationRepository destinationRepository;
    @Mock
    private TourPackageRepository tourPackageRepository;
    @Mock
    private OperationPlanStateMachine stateMachine;
    @Mock
    private OperationPlanReadyValidator readyValidator;
    @Mock
    private OperationPlanExecutionService executionService;
    @Mock
    private OperationResourceAvailabilityService resourceAvailabilityService;
    @Mock
    private OperationVehicleService operationVehicleService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private IncidentService incidentService;
    @Mock
    private ActualHeadcountService actualHeadcountService;
    @Mock
    private VehicleInspectionService vehicleInspectionService;
    @Mock
    private RosterAuthorizationService rosterAuthorizationService;

    private OperationPlanService operationPlanService;

    @BeforeEach
    void setUp() {
        operationPlanService = new OperationPlanServiceImpl(operationPlanRepository,
                operationCheckpointRepository, operationVehicleRepository, operationVehicleRosterRepository,
                operationPlanItemRepository, bookingRosterStudentRepository, tourGuideProfileRepository,
                bookingVersionRepository, bookingRepository, schoolRepository,
                schoolRepresentativeProfileRepository, activityRepository, destinationRepository, tourPackageRepository,
                stateMachine,
                readyValidator, executionService, resourceAvailabilityService, operationVehicleService, eventPublisher,
                incidentService, actualHeadcountService, vehicleInspectionService, rosterAuthorizationService);
        lenient().when(actualHeadcountService.enrichConfig(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(vehicleInspectionService.enrichConfig(any())).thenAnswer(invocation -> invocation.getArgument(0));
        // prepTasks không cần stub — mặc định rỗng ngay từ field initializer của OperationPlan.
        lenient().when(operationVehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(any()))
                .thenReturn(List.of());
        lenient().when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(any()))
                .thenReturn(List.of());
        lenient().when(operationPlanItemRepository.findByOperationPlanIdOrderBySortOrderAsc(any()))
                .thenReturn(List.of());
        lenient().when(operationPlanItemRepository.findByOperationPlanIdAndItemKindOrderBySortOrderAsc(any(), any()))
                .thenReturn(List.of());
        lenient().when(operationPlanItemRepository.existsByOperationPlanIdAndItemKind(any(), any()))
                .thenReturn(false);
        lenient().when(operationPlanItemRepository.deleteDuplicateBoardingAttendance(any())).thenReturn(0);
        lenient().when(operationPlanItemRepository.repointItemsFromDuplicateCheckpoints(any())).thenReturn(0);
        lenient().when(operationCheckpointRepository.deleteDuplicateCheckpointsBySortOrder(any())).thenReturn(0);
        lenient().when(executionService.findIncompleteRequiredAttendanceItems(any())).thenReturn(List.of());
        lenient().when(readyValidator.checkForReviewSubmission(any())).thenReturn(
                ReadyCheckResponse.of(List.of(), List.of(), List.of()));
        lenient().when(bookingRepository.findAllById(any())).thenReturn(List.of());
        lenient().when(schoolRepository.findAllById(any())).thenReturn(List.of());
        lenient().when(tourPackageRepository.findAllById(any())).thenReturn(List.of());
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

        UUID schoolId = UUID.randomUUID();
        Booking booking = new Booking();
        booking.setId(bookingId);
        booking.setSchoolId(schoolId);
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        School school = new School();
        school.setId(schoolId);
        school.setLatitude(21.0285);
        school.setLongitude(105.8542);
        when(schoolRepository.findById(schoolId)).thenReturn(Optional.of(school));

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
        assertThat(saved.get(0).getLatitude()).isEqualTo(21.0285);
        assertThat(saved.get(0).getLongitude()).isEqualTo(105.8542);
        assertThat(saved.get(2).getKind()).isEqualTo("DROPOFF");
        assertThat(saved.get(2).getActivityId()).isNull();
        assertThat(saved.get(2).getLatitude()).isEqualTo(21.0285);
        assertThat(saved.get(2).getLongitude()).isEqualTo(105.8542);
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

    @Test
    void getDetail_backfillsCheckpointsFromAcceptedVersionWhenPlanPointsAtStaleVersion() {
        UUID staleVersionId = UUID.randomUUID();
        UUID acceptedVersionId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setBookingId(UUID.randomUUID());
        plan.setBookingVersionId(staleVersionId);
        plan.setStatus(OperationPlanStatus.PENDING_PLANNING);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationCheckpointRepository.existsByOperationPlanId(plan.getId())).thenReturn(false);
        when(operationVehicleRepository.existsByOperationPlanId(plan.getId())).thenReturn(true);

        BookingVersion accepted = new BookingVersion();
        accepted.setId(acceptedVersionId);
        accepted.setItineraryItems(List.of(
                item(ActivityKind.PICKUP, null, null, Instant.parse("2026-09-01T00:00:00Z")),
                item(ActivityKind.NORMAL, "Tham quan", activityId, Instant.parse("2026-09-01T02:00:00Z"))));
        when(bookingVersionRepository.findByBooking_IdAndStatus(plan.getBookingId(), BookingVersionStatus.ACCEPTED))
                .thenReturn(Optional.of(accepted));
        when(bookingVersionRepository.findById(acceptedVersionId)).thenReturn(Optional.of(accepted));

        Activity activity = new Activity();
        activity.setId(activityId);
        activity.setName("Bảo tàng");
        when(activityRepository.findAllById(any())).thenReturn(List.of(activity));
        when(operationCheckpointRepository.save(any())).thenAnswer(inv -> {
            OperationCheckpoint cp = inv.getArgument(0);
            cp.setId(UUID.randomUUID());
            return cp;
        });
        when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenAnswer(inv -> List.of(
                        checkpoint("PICKUP", "Đón học sinh tại trường", 0),
                        checkpoint("NORMAL", "Tham quan", 1)));

        OperationPlanDetailResponse res = operationPlanService.getDetail(plan.getId());

        assertThat(plan.getBookingVersionId()).isEqualTo(acceptedVersionId);
        assertThat(res.checkpoints()).hasSize(2);
        verify(operationCheckpointRepository, times(2)).save(any());
    }

    private OperationCheckpoint checkpoint(String kind, String name, int sortOrder) {
        OperationCheckpoint cp = new OperationCheckpoint();
        cp.setId(UUID.randomUUID());
        cp.setKind(kind);
        cp.setName(name);
        cp.setSortOrder(sortOrder);
        return cp;
    }

    // ===== updatePlanItem — legType preservation regression (2026-08-26) =====
    // Editing a required ATTENDANCE item's config used to unconditionally force legType to
    // "BOARDING", silently corrupting ALIGHTING/HEADCOUNT items ("Kiểm soát sĩ số xuống xe"). That
    // then made seedBoardingAttendanceIfEmpty's anchorsWithAlightingHeadcount check think the
    // checkpoint had no alighting item and seed a duplicate — which then blocked
    // ensureRequiredAttendanceDone forever (a session nobody knew to open for the phantom
    // duplicate). See OperationPlanServiceImpl.updatePlanItem.

    @Test
    void updatePlanItem_preservesAlightingLegType_whenEditingRequiredAttendanceItemConfig() {
        UUID planId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();

        OperationPlan plan = makePlan(OperationPlanStatus.PENDING_PLANNING, null);
        plan.setId(planId);
        when(operationPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

        OperationCheckpoint checkpoint = checkpoint("DROPOFF", "Trường Đại Học FPT", 3);
        checkpoint.setId(checkpointId);
        checkpoint.setOperationPlanId(planId);
        when(operationCheckpointRepository.findById(checkpointId)).thenReturn(Optional.of(checkpoint));

        OperationPlanItem item = new OperationPlanItem();
        item.setId(itemId);
        item.setOperationPlanId(planId);
        item.setItemKind("ATTENDANCE");
        item.setAnchorCheckpointId(checkpointId);
        item.setRequired(true);
        item.setTitle("Kiểm soát sĩ số xuống xe");
        item.setAttendanceConfig(
                "{\"perVehicle\":true,\"legType\":\"ALIGHTING\",\"attendanceMode\":\"HEADCOUNT\","
                        + "\"faceRecognitionRequired\":false}");
        when(operationPlanItemRepository.findById(itemId)).thenReturn(Optional.of(item));
        lenient().when(executionService.hasRuntimeSessions(itemId)).thenReturn(false);
        when(operationPlanItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdatePlanItemRequest req = new UpdatePlanItemRequest();
        // Only touches faceRecognitionRequired — legType must survive untouched.
        req.setConfig(Map.of("faceRecognitionRequired", true));

        operationPlanService.updatePlanItem(planId, itemId, req, UUID.randomUUID(), true);

        assertThat(item.getActiveConfig()).contains("\"legType\":\"ALIGHTING\"");
        assertThat(item.getActiveConfig()).doesNotContain("\"legType\":\"BOARDING\"");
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

    @Test
    void assignLead_firstAssignWithoutReason_succeeds() {
        OperationPlan plan = makePlan(OperationPlanStatus.PENDING_PLANNING, null);
        UUID newLead = UUID.randomUUID();
        UUID tmAccountId = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AssignLeadRequest req = new AssignLeadRequest();
        req.setOperatorProfileId(newLead);
        operationPlanService.assignLead(plan.getId(), req, tmAccountId);

        assertThat(plan.getLeadOperatorStaffProfileId()).isEqualTo(newLead);
        verify(stateMachine).recordLeadReassignment(plan, tmAccountId, null);
    }

    @Test
    void assignLead_whenReassignWithoutReason_throwsReasonRequired() {
        OperationPlan plan = makePlan(OperationPlanStatus.READY, UUID.randomUUID());
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        AssignLeadRequest req = new AssignLeadRequest();
        req.setOperatorProfileId(UUID.randomUUID());
        req.setReason("   ");

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.assignLead(plan.getId(), req, UUID.randomUUID()));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_LEAD_REASON_REQUIRED");
        verify(stateMachine, never()).recordLeadReassignment(any(), any(), any());
    }

    @Test
    void assignLead_whenSameLead_throwsUnchanged() {
        UUID existingLead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, existingLead);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        AssignLeadRequest req = new AssignLeadRequest();
        req.setOperatorProfileId(existingLead);
        req.setReason("Trùng người");

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.assignLead(plan.getId(), req, UUID.randomUUID()));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_LEAD_UNCHANGED");
        verify(stateMachine, never()).recordLeadReassignment(any(), any(), any());
    }

    @Test
    void assignLead_whenPlanCompleted_throwsLeadLocked() {
        OperationPlan plan = makePlan(OperationPlanStatus.COMPLETED, UUID.randomUUID());
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        AssignLeadRequest req = new AssignLeadRequest();
        req.setOperatorProfileId(UUID.randomUUID());
        req.setReason("Không được đổi");

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.assignLead(plan.getId(), req, UUID.randomUUID()));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_LEAD_LOCKED");
        verify(stateMachine, never()).recordLeadReassignment(any(), any(), any());
    }

    @Test
    void claim_whenPlanCancelled_throwsLeadLocked() {
        OperationPlan plan = makePlan(OperationPlanStatus.CANCELLED, null);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.claim(plan.getId(), UUID.randomUUID(), UUID.randomUUID()));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_LEAD_LOCKED");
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
    void submitForReview_whenChecklistIsIncomplete_doesNotTransition() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, lead);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        ReadyCheckResponse incomplete = ReadyCheckResponse.of(List.of(
                com.ventourkids.management.operationplan.dto.ReadyGateResult.of(
                        "G-CONSENT", false, "Còn phản hồi đồng thuận khuôn mặt.")), List.of(), List.of());
        when(readyValidator.checkForReviewSubmission(plan)).thenReturn(incomplete);

        AppException ex = assertThrows(AppException.class, () -> operationPlanService.submitForReview(
                plan.getId(), UUID.randomUUID(), lead, false));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_REVIEW_PRECONDITION_FAILED");
        verify(stateMachine, never()).transition(any(), any(), any(), any());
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

    @Test
    void checkReady_whenPlanIsPlanning_usesReviewSubmissionCriteria() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, UUID.randomUUID());
        ReadyCheckResponse reviewCheck = ReadyCheckResponse.of(List.of(
                com.ventourkids.management.operationplan.dto.ReadyGateResult.of(
                        "G16-insurance", false, "Chưa tải file bảo hiểm.")), List.of(), List.of());
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(readyValidator.checkForReviewSubmission(plan)).thenReturn(reviewCheck);

        ReadyCheckResponse result = operationPlanService.checkReady(plan.getId());

        assertThat(result).isSameAs(reviewCheck);
        verify(readyValidator).checkForReviewSubmission(plan);
        verify(readyValidator, never()).check(plan);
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
        when(readyValidator.check(plan)).thenReturn(ReadyCheckResponse.of(
                List.of(com.ventourkids.management.operationplan.dto.ReadyGateResult.of(
                        "G11-roster", false, "Danh sách chưa chốt")),
                List.of(),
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
        when(readyValidator.check(plan)).thenReturn(ReadyCheckResponse.of(List.of(), List.of(), List.of()));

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
                () -> operationPlanService.lockRoster(plan.getId(), UUID.randomUUID(), lead, false, null));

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
                () -> operationPlanService.lockRoster(plan.getId(), UUID.randomUUID(), lead, false, null));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_ROSTER_EMPTY");
        verify(stateMachine, never()).recordRosterLock(any(), any(), any());
    }

    @Test
    void lockRoster_onlineWithoutSchoolConfirm_throwsConflict() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, lead);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setChannel(BookingChannel.ONLINE);
        booking.setSchoolRepresentativeProfileId(UUID.randomUUID());
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(bookingRosterStudentRepository.findByOperationPlan_IdAndRosterStatus(plan.getId(), RosterStatus.ACTIVE))
                .thenReturn(List.of(mock(BookingRosterStudent.class)));
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setAccount(mock(com.ventourkids.features.identity.entity.Account.class));
        when(schoolRepresentativeProfileRepository.findById(booking.getSchoolRepresentativeProfileId()))
                .thenReturn(Optional.of(profile));

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.lockRoster(plan.getId(), UUID.randomUUID(), lead, false, null));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_ROSTER_NOT_CONFIRMED_BY_SCHOOL");
    }

    @Test
    void lockRoster_offlineWithoutAttestation_throwsConflict() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, lead);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setChannel(BookingChannel.OFFLINE);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(bookingRosterStudentRepository.findByOperationPlan_IdAndRosterStatus(plan.getId(), RosterStatus.ACTIVE))
                .thenReturn(List.of(mock(BookingRosterStudent.class)));
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.lockRoster(plan.getId(), UUID.randomUUID(), lead, false, null));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_ROSTER_PHONE_ATTESTATION_REQUIRED");
    }

    @Test
    void lockRoster_offlineWithAttestation_setsConfirmAndLock() {
        UUID lead = UUID.randomUUID();
        UUID actorAccountId = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, lead);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setChannel(BookingChannel.OFFLINE);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRosterStudentRepository.findByOperationPlan_IdAndRosterStatus(plan.getId(), RosterStatus.ACTIVE))
                .thenReturn(List.of(mock(BookingRosterStudent.class)));
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));

        LockRosterRequest req = new LockRosterRequest();
        req.setSchoolConfirmedViaPhone(true);
        req.setConfirmationNote("Đã gọi cô Mai xác nhận 45 HS");

        operationPlanService.lockRoster(plan.getId(), actorAccountId, lead, false, req);

        assertThat(plan.getRosterLockedAt()).isNotNull();
        assertThat(plan.getSchoolRosterConfirmedAt()).isNotNull();
        assertThat(plan.getSchoolRosterConfirmationChannel())
                .isEqualTo(OperationPlanServiceImpl.ROSTER_CONFIRM_PHONE_PROXY);
        assertThat(plan.getSchoolRosterConfirmationNote()).contains("cô Mai");
        verify(stateMachine).recordRosterLock(plan, actorAccountId, null);
    }

    @Test
    void lockRoster_onlineAlreadyConfirmed_setsLockOnly() {
        UUID lead = UUID.randomUUID();
        UUID actorAccountId = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, lead);
        plan.setSchoolRosterConfirmedAt(Instant.now());
        plan.setSchoolRosterConfirmationChannel(OperationPlanServiceImpl.ROSTER_CONFIRM_SCHOOL_ONLINE);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setChannel(BookingChannel.ONLINE);
        booking.setSchoolRepresentativeProfileId(UUID.randomUUID());
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRosterStudentRepository.findByOperationPlan_IdAndRosterStatus(plan.getId(), RosterStatus.ACTIVE))
                .thenReturn(List.of(mock(BookingRosterStudent.class)));
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setAccount(mock(com.ventourkids.features.identity.entity.Account.class));
        when(schoolRepresentativeProfileRepository.findById(booking.getSchoolRepresentativeProfileId()))
                .thenReturn(Optional.of(profile));

        operationPlanService.lockRoster(plan.getId(), actorAccountId, lead, false, null);

        assertThat(plan.getRosterLockedAt()).isNotNull();
        verify(stateMachine).recordRosterLock(plan, actorAccountId, null);
    }

    @Test
    void confirmRoster_schoolRepSameSchool_setsConfirmOnly() {
        UUID schoolId = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, null);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setSchoolId(schoolId);
        booking.setChannel(BookingChannel.ONLINE);
        School school = new School();
        school.setId(schoolId);
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setId(UUID.randomUUID());
        profile.setSchool(school);
        UUID actor = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));
        when(schoolRepresentativeProfileRepository.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(plan.getId(), RosterStatus.ACTIVE))
                .thenReturn(3L);

        operationPlanService.confirmRoster(plan.getId(), profile.getId(), actor);

        assertThat(plan.getSchoolRosterConfirmedAt()).isNotNull();
        assertThat(plan.getSchoolRosterConfirmationChannel())
                .isEqualTo(OperationPlanServiceImpl.ROSTER_CONFIRM_SCHOOL_ONLINE);
        assertThat(plan.getRosterLockedAt()).isNull();
    }

    @Test
    void confirmRoster_rejectsWhenNoActiveStudentsImported() {
        UUID schoolId = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, null);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setSchoolId(schoolId);
        booking.setChannel(BookingChannel.ONLINE);
        School school = new School();
        school.setId(schoolId);
        SchoolRepresentativeProfile profile = new SchoolRepresentativeProfile();
        profile.setId(UUID.randomUUID());
        profile.setSchool(school);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));
        when(schoolRepresentativeProfileRepository.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(plan.getId(), RosterStatus.ACTIVE))
                .thenReturn(0L);

        AppException error = assertThrows(AppException.class,
                () -> operationPlanService.confirmRoster(plan.getId(), profile.getId(), UUID.randomUUID()));
        assertThat(error.getCode()).isEqualTo("OPPLAN_ROSTER_EMPTY");
        assertThat(plan.getSchoolRosterConfirmedAt()).isNull();
        verify(operationPlanRepository, never()).save(any());
    }

    @Test
    void getDetailByBooking_opsWithOperationPlanView_skipsRosterScope() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, null);
        when(operationPlanRepository.findByBookingId(plan.getBookingId())).thenReturn(Optional.of(plan));
        when(operationCheckpointRepository.existsByOperationPlanId(plan.getId())).thenReturn(true);
        when(operationVehicleRepository.existsByOperationPlanId(plan.getId())).thenReturn(true);

        OperationPlanDetailResponse res = operationPlanService.getDetailByBooking(
                plan.getBookingId(), UUID.randomUUID(), Set.of("OPERATIONPLAN_VIEW"));

        assertThat(res.id()).isEqualTo(plan.getId());
        verify(rosterAuthorizationService, never()).canImportRosterForBooking(any(), any(), any());
    }

    @Test
    void getDetailByBooking_schoolRepOwnSchool_allowedViaRosterScope() {
        UUID accountId = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.READY, null);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setSchoolId(UUID.randomUUID());
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));
        when(rosterAuthorizationService.canImportRosterForBooking(eq(accountId), any(), eq(booking)))
                .thenReturn(true);
        when(operationPlanRepository.findByBookingId(plan.getBookingId())).thenReturn(Optional.of(plan));
        when(operationCheckpointRepository.existsByOperationPlanId(plan.getId())).thenReturn(true);
        when(operationVehicleRepository.existsByOperationPlanId(plan.getId())).thenReturn(true);

        OperationPlanDetailResponse res = operationPlanService.getDetailByBooking(
                plan.getBookingId(), accountId, Set.of("ROSTER_VIEW"));

        assertThat(res.id()).isEqualTo(plan.getId());
        verify(rosterAuthorizationService).canImportRosterForBooking(eq(accountId), any(), eq(booking));
    }

    @Test
    void getDetailByBooking_schoolRepOtherSchool_forbidden() {
        UUID accountId = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.READY, null);
        Booking booking = new Booking();
        booking.setId(plan.getBookingId());
        booking.setSchoolId(UUID.randomUUID());
        when(bookingRepository.findById(plan.getBookingId())).thenReturn(Optional.of(booking));
        when(rosterAuthorizationService.canImportRosterForBooking(eq(accountId), any(), eq(booking)))
                .thenReturn(false);

        AppException ex = assertThrows(AppException.class, () -> operationPlanService.getDetailByBooking(
                plan.getBookingId(), accountId, Set.of("ROSTER_VIEW")));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_VIEW_FORBIDDEN");
        verify(operationPlanRepository, never()).findByBookingId(any());
    }

    @Test
    void checkReady_doesNotMutateStatus() {
        OperationPlan plan = makePlan(OperationPlanStatus.APPROVED, null);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(readyValidator.check(plan)).thenReturn(ReadyCheckResponse.of(List.of(), List.of(), List.of()));

        operationPlanService.checkReady(plan.getId());

        verify(operationPlanRepository, never()).save(any());
        verify(stateMachine, never()).transition(any(), any(), any(), any());
    }

    // ===== completeManually =====

    @Test
    void completeManually_whenInProgress_transitionsComplete() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.IN_PROGRESS, lead);
        UUID actorAccountId = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        operationPlanService.completeManually(plan.getId(), actorAccountId, lead, false, "Hoàn tất chuyến", false);

        verify(stateMachine).transition(plan, OperationPlanTransitionEvent.COMPLETE, actorAccountId, "Hoàn tất chuyến");
        verify(operationPlanRepository).save(plan);
        verify(incidentService).archiveIncidentsForCompletedPlan(plan.getId(), plan.getBookingId());
    }

    @Test
    void completeManually_whenRequiredAttendanceIncomplete_blocksLead() {
        UUID lead = UUID.randomUUID();
        UUID missingItem = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.IN_PROGRESS, lead);
        UUID actorAccountId = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(executionService.findIncompleteRequiredAttendanceItems(plan.getId()))
                .thenReturn(List.of(missingItem));

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.completeManually(
                        plan.getId(), actorAccountId, lead, false, "Hoàn tất chuyến", false));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_REQUIRED_ATTENDANCE_INCOMPLETE");
        verify(stateMachine, never()).transition(any(), any(), any(), any());
        verify(operationPlanRepository, never()).save(any());
        verify(incidentService, never()).archiveIncidentsForCompletedPlan(any(), any());
    }

    @Test
    void completeManually_whenManagerOverridesRequiredAttendance_recordsReason() {
        UUID missingItem = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.IN_PROGRESS, null);
        UUID actorAccountId = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationPlanRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(executionService.findIncompleteRequiredAttendanceItems(plan.getId()))
                .thenReturn(List.of(missingItem));

        operationPlanService.completeManually(
                plan.getId(), actorAccountId, null, true, "Sự cố thiết bị", true);

        verify(stateMachine).transition(eq(plan), eq(OperationPlanTransitionEvent.COMPLETE),
                eq(actorAccountId), argThat(reason ->
                        reason.contains("[OVERRIDE_REQUIRED_ATTENDANCE]")
                                && reason.contains("Sự cố thiết bị")
                                && reason.contains(missingItem.toString())));
        verify(operationPlanRepository).save(plan);
    }

    @Test
    void completeManually_whenNotInProgress_propagatesInvalidTransition() {
        UUID lead = UUID.randomUUID();
        OperationPlan plan = makePlan(OperationPlanStatus.READY, lead);
        UUID actorAccountId = UUID.randomUUID();
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        org.mockito.Mockito.doThrow(new AppException("OPPLAN_INVALID_STATUS_TRANSITION",
                        "Invalid operation plan status transition",
                        org.springframework.http.HttpStatus.CONFLICT))
                .when(stateMachine)
                .transition(plan, OperationPlanTransitionEvent.COMPLETE, actorAccountId, null);

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.completeManually(plan.getId(), actorAccountId, lead, false, null, false));

        assertThat(ex.getCode()).isEqualTo("OPPLAN_INVALID_STATUS_TRANSITION");
        verify(operationPlanRepository, never()).save(any());
    }

    // ===== CONTENT checkpoint CRUD (destination fixed) =====

    @Test
    void createCheckpoint_sameDestination_insertsContent() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, UUID.randomUUID());
        UUID destId = UUID.randomUUID();
        UUID existingActId = UUID.randomUUID();
        UUID newActId = UUID.randomUUID();

        Destination dest = destination(destId, "FPT Software", 10.0, 106.0);
        Activity existingAct = activity(existingActId, "Tham quan", dest);
        Activity newAct = activity(newActId, "Ăn trưa", dest);

        OperationCheckpoint pickup = checkpointOnPlan(plan.getId(), "PICKUP", "Đón", 0, null);
        OperationCheckpoint content = checkpointOnPlan(plan.getId(), "NORMAL", "Tham quan", 1, existingActId);
        content.setDestinationId(destId);
        OperationCheckpoint dropoff = checkpointOnPlan(plan.getId(), "DROPOFF", "Trả", 2, null);
        List<OperationCheckpoint> cps = new ArrayList<>(List.of(pickup, content, dropoff));

        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(activityRepository.findById(newActId)).thenReturn(Optional.of(newAct));
        stubActivityMeta(existingAct, newAct);
        when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenAnswer(inv -> cps.stream()
                        .sorted(java.util.Comparator.comparingInt(OperationCheckpoint::getSortOrder))
                        .toList());
        when(operationCheckpointRepository.save(any())).thenAnswer(inv -> {
            OperationCheckpoint cp = inv.getArgument(0);
            if (cp.getId() == null) {
                cp.setId(UUID.randomUUID());
            }
            boolean found = false;
            for (int i = 0; i < cps.size(); i++) {
                if (cps.get(i).getId().equals(cp.getId())) {
                    cps.set(i, cp);
                    found = true;
                    break;
                }
            }
            if (!found) {
                cps.add(cp);
            }
            return cp;
        });

        CreateCheckpointRequest req = new CreateCheckpointRequest();
        req.setActivityId(newActId);
        req.setPlannedStart(Instant.parse("2026-09-01T04:00:00Z"));

        OperationCheckpointResponse res = operationPlanService.createCheckpoint(
                plan.getId(), req, UUID.randomUUID(), false);

        assertThat(res.activityId()).isEqualTo(newActId);
        assertThat(res.name()).isEqualTo("Ăn trưa");
        assertThat(res.destinationId()).isEqualTo(destId);
        assertThat(res.latitude()).isEqualTo(10.0);
        assertThat(cps).hasSize(4);
        assertThat(cps.stream().map(OperationCheckpoint::getSortOrder).sorted().toList())
                .containsExactly(0, 1, 2, 3);
    }

    @Test
    void createCheckpoint_freeForm_underExistingDestination() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, UUID.randomUUID());
        UUID destId = UUID.randomUUID();
        UUID existingActId = UUID.randomUUID();
        Destination dest = destination(destId, "FPT Software", 10.0, 106.0);
        Activity existingAct = activity(existingActId, "Tham quan", dest);

        OperationCheckpoint content = checkpointOnPlan(plan.getId(), "NORMAL", "Tham quan", 0, existingActId);
        content.setDestinationId(destId);
        List<OperationCheckpoint> cps = new ArrayList<>(List.of(content));

        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(destinationRepository.findById(destId)).thenReturn(Optional.of(dest));
        when(destinationRepository.findAllById(any())).thenReturn(List.of(dest));
        stubActivityMeta(existingAct);
        when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenAnswer(inv -> cps.stream()
                        .sorted(java.util.Comparator.comparingInt(OperationCheckpoint::getSortOrder))
                        .toList());
        when(operationCheckpointRepository.save(any())).thenAnswer(inv -> {
            OperationCheckpoint cp = inv.getArgument(0);
            if (cp.getId() == null) {
                cp.setId(UUID.randomUUID());
            }
            boolean found = false;
            for (int i = 0; i < cps.size(); i++) {
                if (cps.get(i).getId().equals(cp.getId())) {
                    cps.set(i, cp);
                    found = true;
                    break;
                }
            }
            if (!found) {
                cps.add(cp);
            }
            return cp;
        });

        CreateCheckpointRequest req = new CreateCheckpointRequest();
        req.setDestinationId(destId);
        req.setName("Hoạt động phát sinh");
        req.setDescription("Ghi chú tự do");
        req.setPlannedStart(Instant.parse("2026-09-01T05:00:00Z"));

        OperationCheckpointResponse res = operationPlanService.createCheckpoint(
                plan.getId(), req, UUID.randomUUID(), false);

        assertThat(res.activityId()).isNull();
        assertThat(res.name()).isEqualTo("Hoạt động phát sinh");
        assertThat(res.destinationId()).isEqualTo(destId);
        assertThat(res.destinationName()).isEqualTo("FPT Software");
        assertThat(res.latitude()).isEqualTo(10.0);
    }

    @Test
    void createCheckpoint_foreignDestination_rejected() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, UUID.randomUUID());
        UUID onPlanDest = UUID.randomUUID();
        UUID foreignDest = UUID.randomUUID();
        UUID existingActId = UUID.randomUUID();
        UUID foreignActId = UUID.randomUUID();

        Activity existingAct = activity(existingActId, "Visit", destination(onPlanDest, "FPT", 1.0, 2.0));
        Activity foreignAct = activity(foreignActId, "Other", destination(foreignDest, "Other", 3.0, 4.0));

        OperationCheckpoint content = checkpointOnPlan(plan.getId(), "NORMAL", "Visit", 0, existingActId);
        content.setDestinationId(onPlanDest);
        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(activityRepository.findById(foreignActId)).thenReturn(Optional.of(foreignAct));
        stubActivityMeta(existingAct, foreignAct);
        when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenReturn(List.of(content));

        CreateCheckpointRequest req = new CreateCheckpointRequest();
        req.setActivityId(foreignActId);

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.createCheckpoint(plan.getId(), req, UUID.randomUUID(), false));
        assertThat(ex.getCode()).isEqualTo("OPPLAN_CHECKPOINT_DESTINATION_NOT_ON_PLAN");
        verify(operationCheckpointRepository, never()).save(any());
    }

    @Test
    void deleteCheckpoint_lastInDestination_rejected() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, UUID.randomUUID());
        UUID destId = UUID.randomUUID();
        UUID actId = UUID.randomUUID();
        Activity act = activity(actId, "Only", destination(destId, "FPT", 1.0, 2.0));
        OperationCheckpoint only = checkpointOnPlan(plan.getId(), "NORMAL", "Only", 0, actId);

        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationCheckpointRepository.findById(only.getId())).thenReturn(Optional.of(only));
        when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenReturn(List.of(only));
        stubActivityMeta(act);

        AppException ex = assertThrows(AppException.class,
                () -> operationPlanService.deleteCheckpoint(plan.getId(), only.getId(), UUID.randomUUID(), false));
        assertThat(ex.getCode()).isEqualTo("OPPLAN_CHECKPOINT_LAST_IN_DESTINATION");
        verify(operationCheckpointRepository, never()).delete(any());
    }

    @Test
    void deleteCheckpoint_midContent_movesRequiredBoardingAndDeletes() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING, UUID.randomUUID());
        UUID destId = UUID.randomUUID();
        UUID act1 = UUID.randomUUID();
        UUID act2 = UUID.randomUUID();
        Destination dest = destination(destId, "FPT Software", 10.0, 106.0);
        Activity a1 = activity(act1, "Visit", dest);
        Activity a2 = activity(act2, "Lunch", dest);

        OperationCheckpoint first = checkpointOnPlan(plan.getId(), "NORMAL", "Visit", 0, act1);
        OperationCheckpoint last = checkpointOnPlan(plan.getId(), "NORMAL", "Lunch", 1, act2);
        OperationCheckpoint dropoff = checkpointOnPlan(plan.getId(), "DROPOFF", "Trả", 2, null);
        List<OperationCheckpoint> cps = new ArrayList<>(List.of(first, last, dropoff));

        OperationPlanItem boarding = new OperationPlanItem();
        boarding.setId(UUID.randomUUID());
        boarding.setOperationPlanId(plan.getId());
        boarding.setItemKind("ATTENDANCE");
        boarding.setRequired(true);
        boarding.setAnchorCheckpointId(first.getId());
        boarding.setActivityId(act1);
        boarding.setTitle("Điểm danh lên xe rời FPT Software");
        boarding.setAttendanceConfig("{\"perVehicle\":true,\"legType\":\"BOARDING\"}");
        boarding.setSortOrder(0);
        List<OperationPlanItem> items = new ArrayList<>(List.of(boarding));

        when(operationPlanRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(operationCheckpointRepository.findById(first.getId())).thenReturn(Optional.of(first));
        when(operationCheckpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenAnswer(inv -> cps.stream()
                        .sorted(java.util.Comparator.comparingInt(OperationCheckpoint::getSortOrder))
                        .toList());
        when(operationPlanItemRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenAnswer(inv -> new ArrayList<>(items));
        when(executionService.hasRuntimeSessions(boarding.getId())).thenReturn(false);
        stubActivityMeta(a1, a2);
        when(operationCheckpointRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        org.mockito.Mockito.doAnswer(inv -> {
            OperationCheckpoint cp = inv.getArgument(0);
            cps.removeIf(c -> c.getId().equals(cp.getId()));
            return null;
        }).when(operationCheckpointRepository).delete(any());
        when(operationPlanItemRepository.saveAll(any())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            List<OperationPlanItem> saved = (List<OperationPlanItem>) inv.getArgument(0);
            for (OperationPlanItem item : saved) {
                items.removeIf(existing -> existing.getId().equals(item.getId()));
                items.add(item);
            }
            return saved;
        });

        operationPlanService.deleteCheckpoint(plan.getId(), first.getId(), UUID.randomUUID(), false);

        verify(operationCheckpointRepository).delete(first);
        assertThat(cps.stream().map(OperationCheckpoint::getId)).doesNotContain(first.getId());
        assertThat(boarding.getAnchorCheckpointId()).isEqualTo(last.getId());
        assertThat(boarding.getActivityId()).isEqualTo(act2);
    }

    private Destination destination(UUID id, String name, double lat, double lng) {
        Destination dest = new Destination();
        dest.setId(id);
        dest.setName(name);
        dest.setLatitude(lat);
        dest.setLongitude(lng);
        return dest;
    }

    private Activity activity(UUID id, String name, Destination dest) {
        Activity activity = new Activity();
        activity.setId(id);
        activity.setName(name);
        activity.setStatus(ActivityStatus.ACTIVE);
        activity.setKind(ActivityKind.NORMAL);
        activity.setDestination(dest);
        return activity;
    }

    private OperationCheckpoint checkpointOnPlan(UUID planId, String kind, String name, int sortOrder,
            UUID activityId) {
        OperationCheckpoint cp = checkpoint(kind, name, sortOrder);
        cp.setOperationPlanId(planId);
        cp.setActivityId(activityId);
        return cp;
    }

    private void stubActivityMeta(Activity... activities) {
        when(activityRepository.findAllById(any())).thenAnswer(inv -> {
            Iterable<UUID> ids = inv.getArgument(0);
            Set<UUID> wanted = new HashSet<>();
            ids.forEach(wanted::add);
            List<Activity> out = new ArrayList<>();
            for (Activity activity : activities) {
                if (wanted.contains(activity.getId())) {
                    out.add(activity);
                }
            }
            return out;
        });
    }
}
