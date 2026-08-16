package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.common.validation.PhoneNumberValidator;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.AccompanyingParticipantRole;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.service.TrackerAssignmentService;
import com.ventourkids.management.gpsdevice.entity.Tracker;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import com.ventourkids.management.gpsdevice.repository.TrackerRepository;
import com.ventourkids.management.gpsdevice.service.TrackerService;
import com.ventourkids.management.operationplan.dto.AssignAccompanyingVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignStudentVehicleRequest;
import com.ventourkids.management.operationplan.dto.AssignVehicleGuideRequest;
import com.ventourkids.management.operationplan.dto.AssignVehicleTrackerRequest;
import com.ventourkids.management.operationplan.dto.CreateOperationVehicleRequest;
import com.ventourkids.management.operationplan.dto.LinkVehicleRequest;
import com.ventourkids.management.operationplan.dto.OperationVehicleResponse;
import com.ventourkids.management.operationplan.dto.PlaceVehicleGuideRequest;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.transportsupplier.repository.VehicleRepository;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-OPPLAN-TDD-002 §Nhóm D (TC-131/132/133) + TC-115 (BR-36) — rewritten for the
 * operation_groups → operation_vehicles merge: guide/tracker now live on OperationVehicle directly,
 * and student assignment is tracked via OperationVehicleRoster (active-row history, plan-scoped
 * lookup) instead of a direct FK on the roster row.
 */
@ExtendWith(MockitoExtension.class)
class OperationVehicleServiceImplTest {

    @Mock
    private OperationVehicleRepository vehicleRepository;
    @Mock
    private OperationVehicleRosterRepository vehicleRosterRepository;
    @Mock
    private OperationPlanRepository planRepository;
    @Mock
    private VehicleRepository registryVehicleRepository;
    @Mock
    private BookingRosterStudentRepository rosterStudentRepository;
    @Mock
    private BookingRosterAccompanyingRepository accompanyingRepository;
    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock
    private TrackerRepository trackerRepository;
    @Mock
    private TrackerService trackerService;
    @Mock
    private TrackerAssignmentRepository trackerAssignmentRepository;
    @Mock
    private TrackerAssignmentService trackerAssignmentService;
    @Mock
    private OperationResourceAvailabilityService resourceAvailabilityService;
    @Mock
    private com.ventourkids.features.roster.service.BookingRosterAccompanyingService accompanyingService;
    @Mock
    private com.ventourkids.features.booking.repository.BookingRepository bookingRepository;
    @Mock
    private PhoneNumberValidator phoneNumberValidator;

    private OperationVehicleService service;

    @BeforeEach
    void setUp() {
        service = new OperationVehicleServiceImpl(vehicleRepository, vehicleRosterRepository, planRepository,
                registryVehicleRepository, rosterStudentRepository, accompanyingRepository,
                tourGuideProfileRepository, trackerRepository, trackerService, trackerAssignmentRepository,
                trackerAssignmentService, resourceAvailabilityService, accompanyingService, bookingRepository,
                phoneNumberValidator);
    }

    private OperationPlan makePlan(OperationPlanStatus status) {
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setStatus(status);
        return plan;
    }

    private OperationVehicle makeVehicle(UUID planId) {
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setOperationPlanId(planId);
        vehicle.setVehicleType("Xe 30 chỗ");
        return vehicle;
    }

    // TC-115 — sửa xe khi READY mà không phải TM/Admin → OPPLAN_LOCKED_CHANGE_FORBIDDEN (BR-36).
    @Test
    void create_whenPlanReadyAndActorNotManager_throwsLockedChangeForbidden() {
        OperationPlan plan = makePlan(OperationPlanStatus.READY);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        CreateOperationVehicleRequest req = new CreateOperationVehicleRequest();
        req.setVehicleType("Xe 30 chỗ");

        assertThatThrownBy(() -> service.create(plan.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_LOCKED_CHANGE_FORBIDDEN");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void create_whenPlanReadyButActorIsManager_allowsAuthorizedOverride() {
        OperationPlan plan = makePlan(OperationPlanStatus.READY);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CreateOperationVehicleRequest req = new CreateOperationVehicleRequest();
        req.setVehicleType("Xe 30 chỗ");

        OperationVehicleResponse res = service.create(plan.getId(), req, UUID.randomUUID(), true);

        assertThat(res.vehicleType()).isEqualTo("Xe 30 chỗ");
    }

    // OPPLAN-TC-131 — xếp em vào xe: tạo dòng operation_vehicle_rosters active mới.
    @Test
    void assignStudent_createsActiveVehicleRosterRow() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        BookingRosterStudent student = mockStudent(plan.getId());
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(rosterStudentRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(vehicleRosterRepository.findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(
                plan.getId(), student.getId())).thenReturn(Optional.empty());
        when(vehicleRosterRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AssignStudentVehicleRequest req = new AssignStudentVehicleRequest();
        req.setOperationVehicleId(vehicle.getId());
        service.assignStudent(plan.getId(), student.getId(), req, UUID.randomUUID(), false);

        ArgumentCaptor<OperationVehicleRoster> captor = ArgumentCaptor.forClass(OperationVehicleRoster.class);
        verify(vehicleRosterRepository).save(captor.capture());
        assertThat(captor.getValue().getOperationVehicleId()).isEqualTo(vehicle.getId());
        assertThat(captor.getValue().getRosterStudentId()).isEqualTo(student.getId());
    }

    @Test
    void assignStudent_nullVehicleId_deactivatesCurrentAssignment() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        BookingRosterStudent student = mockStudent(plan.getId());
        OperationVehicleRoster existing = new OperationVehicleRoster(
                plan.getId(), UUID.randomUUID(), student.getId(), UUID.randomUUID());
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(rosterStudentRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(vehicleRosterRepository.findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(
                plan.getId(), student.getId())).thenReturn(Optional.of(existing));

        AssignStudentVehicleRequest req = new AssignStudentVehicleRequest();
        req.setOperationVehicleId(null);
        service.assignStudent(plan.getId(), student.getId(), req, UUID.randomUUID(), false);

        assertThat(existing.isActive()).isFalse();
        verify(vehicleRosterRepository).save(existing);
        verify(vehicleRepository, never()).findById(any());
    }

    // ===== assignAccompanying (nối dây booking_roster_accompanying.operation_vehicle_id, 2026-07-24) =====

    @Test
    void assignAccompanying_setsOperationVehicleId() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        BookingRosterAccompanying adult = mockAccompanying(plan.getId());
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(accompanyingRepository.findById(adult.getId())).thenReturn(Optional.of(adult));
        when(accompanyingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AssignAccompanyingVehicleRequest req = new AssignAccompanyingVehicleRequest();
        req.setOperationVehicleId(vehicle.getId());
        service.assignAccompanying(plan.getId(), adult.getId(), req, UUID.randomUUID(), false);

        verify(adult).setOperationVehicleId(vehicle.getId());
        verify(accompanyingRepository).save(adult);
    }

    @Test
    void assignAccompanying_nullVehicleId_clearsAssignment() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        BookingRosterAccompanying adult = mockAccompanying(plan.getId());
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(accompanyingRepository.findById(adult.getId())).thenReturn(Optional.of(adult));
        when(accompanyingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AssignAccompanyingVehicleRequest req = new AssignAccompanyingVehicleRequest();
        req.setOperationVehicleId(null);
        service.assignAccompanying(plan.getId(), adult.getId(), req, UUID.randomUUID(), false);

        verify(adult).setOperationVehicleId(null);
        verify(vehicleRepository, never()).findById(any());
    }

    @Test
    void assignAccompanying_whenNotBelongingToPlan_throwsNotFound() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        BookingRosterAccompanying adult = mockAccompanying(UUID.randomUUID());
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(accompanyingRepository.findById(adult.getId())).thenReturn(Optional.of(adult));

        AssignAccompanyingVehicleRequest req = new AssignAccompanyingVehicleRequest();
        req.setOperationVehicleId(UUID.randomUUID());

        assertThatThrownBy(() -> service.assignAccompanying(plan.getId(), adult.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "ACCOMPANYING_NOT_FOUND");
        verify(accompanyingRepository, never()).save(any());
    }

    // OPPLAN-TC-132 — gán HDV INACTIVE → chặn TGD_GUIDE_NOT_ACTIVE.
    @Test
    void assignGuide_whenGuideInactive_throwsNotActive() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        TourGuideProfile inactiveGuide = new TourGuideProfile();
        inactiveGuide.setId(UUID.randomUUID());
        inactiveGuide.setStatus(TourGuideStatus.INACTIVE);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(tourGuideProfileRepository.findById(inactiveGuide.getId())).thenReturn(Optional.of(inactiveGuide));

        AssignVehicleGuideRequest req = new AssignVehicleGuideRequest();
        req.setTourGuideProfileId(inactiveGuide.getId());

        assertThatThrownBy(() -> service.assignGuide(plan.getId(), vehicle.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "TGD_GUIDE_NOT_ACTIVE");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void assignGuide_whenGuideActive_assigns() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        TourGuideProfile activeGuide = new TourGuideProfile();
        activeGuide.setId(UUID.randomUUID());
        activeGuide.setStatus(TourGuideStatus.ACTIVE);
        Account account = new Account();
        account.setFullName("Trần Văn B");
        activeGuide.setAccount(account);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(tourGuideProfileRepository.findById(activeGuide.getId())).thenReturn(Optional.of(activeGuide));
        when(accompanyingRepository.findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
                vehicle.getId(), AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of());
        when(vehicleRepository.existsByOperationPlanIdAndTourGuideProfileIdAndIdNot(
                plan.getId(), activeGuide.getId(), vehicle.getId())).thenReturn(false);
        when(accompanyingRepository.findByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                plan.getId(), AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of());
        when(vehicleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId()))
                .thenReturn(0L);

        AssignVehicleGuideRequest req = new AssignVehicleGuideRequest();
        req.setTourGuideProfileId(activeGuide.getId());
        OperationVehicleResponse res = service.assignGuide(plan.getId(), vehicle.getId(), req, UUID.randomUUID(),
                false);

        assertThat(res.tourGuideProfileId()).isEqualTo(activeGuide.getId());
        assertThat(res.tourGuideFullName()).isEqualTo("Trần Văn B");
        verify(resourceAvailabilityService).validateGuide(plan.getId(), activeGuide.getId());
    }

    @Test
    void assignGuide_whenGuideAlreadyOnOtherVehicle_throwsConflict() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        TourGuideProfile activeGuide = new TourGuideProfile();
        activeGuide.setId(UUID.randomUUID());
        activeGuide.setStatus(TourGuideStatus.ACTIVE);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(tourGuideProfileRepository.findById(activeGuide.getId())).thenReturn(Optional.of(activeGuide));
        when(vehicleRepository.existsByOperationPlanIdAndTourGuideProfileIdAndIdNot(
                plan.getId(), activeGuide.getId(), vehicle.getId())).thenReturn(true);

        AssignVehicleGuideRequest req = new AssignVehicleGuideRequest();
        req.setTourGuideProfileId(activeGuide.getId());

        assertThatThrownBy(() -> service.assignGuide(plan.getId(), vehicle.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_GUIDE_ALREADY_ON_VEHICLE");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void assignAccompanying_tourGuide_callsValidateGuideAndSyncsPrimary() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        UUID guideProfileId = UUID.randomUUID();
        BookingRosterAccompanying adult = mockAccompanying(plan.getId());
        when(adult.getParticipantRole()).thenReturn(AccompanyingParticipantRole.TOUR_GUIDE);
        when(adult.getUserProfileId()).thenReturn(guideProfileId);
        when(adult.getOperationVehicleId()).thenReturn(null);
        TourGuideProfile activeGuide = new TourGuideProfile();
        activeGuide.setId(guideProfileId);
        activeGuide.setStatus(TourGuideStatus.ACTIVE);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(accompanyingRepository.findById(adult.getId())).thenReturn(Optional.of(adult));
        when(accompanyingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(accompanyingRepository.findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
                vehicle.getId(), AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of());
        when(vehicleRepository.existsByOperationPlanIdAndTourGuideProfileIdAndIdNot(
                plan.getId(), guideProfileId, vehicle.getId())).thenReturn(false);
        when(accompanyingRepository.findByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                plan.getId(), AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of());
        when(tourGuideProfileRepository.findById(guideProfileId)).thenReturn(Optional.of(activeGuide));
        when(vehicleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AssignAccompanyingVehicleRequest req = new AssignAccompanyingVehicleRequest();
        req.setOperationVehicleId(vehicle.getId());
        service.assignAccompanying(plan.getId(), adult.getId(), req, UUID.randomUUID(), false);

        verify(resourceAvailabilityService).validateGuide(plan.getId(), guideProfileId);
        assertThat(vehicle.getTourGuideProfileId()).isEqualTo(guideProfileId);
    }

    @Test
    void assignAccompanying_tourGuide_whenSlotOccupied_throwsConflict() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        BookingRosterAccompanying existing = mockAccompanying(plan.getId());
        when(existing.getId()).thenReturn(UUID.randomUUID());
        BookingRosterAccompanying adult = mockAccompanying(plan.getId());
        when(adult.getParticipantRole()).thenReturn(AccompanyingParticipantRole.TOUR_GUIDE);
        when(adult.getUserProfileId()).thenReturn(UUID.randomUUID());
        when(adult.getOperationVehicleId()).thenReturn(null);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(accompanyingRepository.findById(adult.getId())).thenReturn(Optional.of(adult));
        when(accompanyingRepository.findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
                vehicle.getId(), AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of(existing));

        AssignAccompanyingVehicleRequest req = new AssignAccompanyingVehicleRequest();
        req.setOperationVehicleId(vehicle.getId());

        assertThatThrownBy(() -> service.assignAccompanying(plan.getId(), adult.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_GUIDE_SLOT_OCCUPIED");
        verify(accompanyingRepository, never()).save(any());
    }

    @Test
    void assignAccompanying_tourGuide_whenAlreadyOnOtherVehicle_throwsConflict() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        UUID otherVehicleId = UUID.randomUUID();
        UUID guideProfileId = UUID.randomUUID();
        BookingRosterAccompanying adult = mockAccompanying(plan.getId());
        when(adult.getParticipantRole()).thenReturn(AccompanyingParticipantRole.TOUR_GUIDE);
        when(adult.getUserProfileId()).thenReturn(guideProfileId);
        when(adult.getOperationVehicleId()).thenReturn(null);
        BookingRosterAccompanying otherPlacement = mockAccompanying(plan.getId());
        when(otherPlacement.getId()).thenReturn(UUID.randomUUID());
        when(otherPlacement.getUserProfileId()).thenReturn(guideProfileId);
        when(otherPlacement.getOperationVehicleId()).thenReturn(otherVehicleId);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(accompanyingRepository.findById(adult.getId())).thenReturn(Optional.of(adult));
        when(accompanyingRepository.findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
                vehicle.getId(), AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of());
        when(vehicleRepository.existsByOperationPlanIdAndTourGuideProfileIdAndIdNot(
                plan.getId(), guideProfileId, vehicle.getId())).thenReturn(false);
        when(accompanyingRepository.findByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                plan.getId(), AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of(otherPlacement));

        AssignAccompanyingVehicleRequest req = new AssignAccompanyingVehicleRequest();
        req.setOperationVehicleId(vehicle.getId());

        assertThatThrownBy(() -> service.assignAccompanying(plan.getId(), adult.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_GUIDE_ALREADY_ON_VEHICLE");
        verify(accompanyingRepository, never()).save(any());
    }

    @Test
    void placeGuide_withAccompanyingId_assignsAndSyncsPrimary() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        UUID guideProfileId = UUID.randomUUID();
        BookingRosterAccompanying adult = mockAccompanying(plan.getId());
        when(adult.getParticipantRole()).thenReturn(AccompanyingParticipantRole.TOUR_GUIDE);
        when(adult.getUserProfileId()).thenReturn(guideProfileId);
        when(adult.getOperationVehicleId()).thenReturn(null);
        TourGuideProfile activeGuide = new TourGuideProfile();
        activeGuide.setId(guideProfileId);
        activeGuide.setStatus(TourGuideStatus.ACTIVE);
        Account account = new Account();
        account.setFullName("Nguyễn Văn A");
        activeGuide.setAccount(account);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(accompanyingRepository.findById(adult.getId())).thenReturn(Optional.of(adult));
        when(accompanyingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(accompanyingRepository.findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
                vehicle.getId(), AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of());
        when(vehicleRepository.existsByOperationPlanIdAndTourGuideProfileIdAndIdNot(
                plan.getId(), guideProfileId, vehicle.getId())).thenReturn(false);
        when(accompanyingRepository.findByOperationPlan_IdAndParticipantRoleAndRosterStatus(
                plan.getId(), AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of());
        when(tourGuideProfileRepository.findById(guideProfileId)).thenReturn(Optional.of(activeGuide));
        when(vehicleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId()))
                .thenReturn(0L);

        PlaceVehicleGuideRequest req = new PlaceVehicleGuideRequest();
        req.setAccompanyingId(adult.getId());
        OperationVehicleResponse res = service.placeGuide(plan.getId(), vehicle.getId(), req,
                UUID.randomUUID(), false);

        verify(adult).setOperationVehicleId(vehicle.getId());
        assertThat(vehicle.getTourGuideProfileId()).isEqualTo(guideProfileId);
        assertThat(res.tourGuideProfileId()).isEqualTo(guideProfileId);
        verify(resourceAvailabilityService).validateGuide(plan.getId(), guideProfileId);
    }

    @Test
    void clearGuidePlacement_clearsAccompanyingAndPrimary() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        UUID guideProfileId = UUID.randomUUID();
        vehicle.setTourGuideProfileId(guideProfileId);
        BookingRosterAccompanying adult = mockAccompanying(plan.getId());
        when(adult.getParticipantRole()).thenReturn(AccompanyingParticipantRole.TOUR_GUIDE);
        when(adult.getUserProfileId()).thenReturn(guideProfileId);
        when(adult.getOperationVehicleId()).thenReturn(vehicle.getId());
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(accompanyingRepository.findByOperationVehicleIdAndParticipantRoleAndRosterStatus(
                vehicle.getId(), AccompanyingParticipantRole.TOUR_GUIDE, AccompanyingRosterStatus.ACTIVE))
                .thenReturn(List.of(adult));
        when(accompanyingRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(vehicleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId()))
                .thenReturn(0L);

        OperationVehicleResponse res = service.clearGuidePlacement(plan.getId(), vehicle.getId(),
                UUID.randomUUID(), false);

        verify(adult).setOperationVehicleId(null);
        assertThat(vehicle.getTourGuideProfileId()).isNull();
        assertThat(res.tourGuideProfileId()).isNull();
    }

    // Gán tracker không AVAILABLE → chặn (mirror TC-132 cho R3).
    @Test
    void assignTracker_whenNotAvailable_throws() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        Tracker tracker = new Tracker();
        tracker.setDeviceCode("VTK-0001");
        tracker.setStatus(TrackerStatus.MAINTENANCE);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(trackerRepository.findByDeviceCode("VTK-0001")).thenReturn(Optional.of(tracker));
        AssignVehicleTrackerRequest req = new AssignVehicleTrackerRequest();
        req.setDeviceCode("vtk-0001");

        assertThatThrownBy(() -> service.assignTracker(plan.getId(), vehicle.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "TRK_DEVICE_NOT_AVAILABLE");
    }

    @Test
    void link_whenVehicleAlreadyLinkedInSamePlan_throwsConflict() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle slot = makeVehicle(plan.getId());
        com.ventourkids.management.transportsupplier.entity.Vehicle registryVehicle =
                new com.ventourkids.management.transportsupplier.entity.Vehicle();
        registryVehicle.setId(UUID.randomUUID());
        registryVehicle.setStatus(com.ventourkids.management.transportsupplier.entity.VehicleStatus.ACTIVE);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(slot.getId())).thenReturn(Optional.of(slot));
        when(registryVehicleRepository.findById(registryVehicle.getId())).thenReturn(Optional.of(registryVehicle));
        when(vehicleRepository.existsByOperationPlanIdAndVehicleIdAndIdNot(
                plan.getId(), registryVehicle.getId(), slot.getId())).thenReturn(true);

        LinkVehicleRequest req = new LinkVehicleRequest();
        req.setVehicleId(registryVehicle.getId());

        assertThatThrownBy(() -> service.link(plan.getId(), slot.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_VEHICLE_ALREADY_LINKED");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void link_whenRegistryVehicleCannotFitAssignedPeople_rejectsLink() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle slot = makeVehicle(plan.getId());
        com.ventourkids.management.transportsupplier.entity.Vehicle registryVehicle =
                new com.ventourkids.management.transportsupplier.entity.Vehicle();
        registryVehicle.setId(UUID.randomUUID());
        registryVehicle.setStatus(com.ventourkids.management.transportsupplier.entity.VehicleStatus.ACTIVE);
        registryVehicle.setSeatCapacity(16);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(slot.getId())).thenReturn(Optional.of(slot));
        when(registryVehicleRepository.findById(registryVehicle.getId())).thenReturn(Optional.of(registryVehicle));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(slot.getId())).thenReturn(15L);
        when(accompanyingRepository.countByOperationVehicleIdAndRosterStatus(
                slot.getId(), AccompanyingRosterStatus.ACTIVE)).thenReturn(2L);

        LinkVehicleRequest req = new LinkVehicleRequest();
        req.setVehicleId(registryVehicle.getId());

        assertThatThrownBy(() -> service.link(plan.getId(), slot.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_VEHICLE_INSUFFICIENT_CAPACITY");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void assignTracker_whenTrackerAlreadyReservedInSamePlan_throwsConflict() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle slot = makeVehicle(plan.getId());
        Tracker tracker = new Tracker();
        tracker.setDeviceCode("VTK-0001");
        tracker.setStatus(TrackerStatus.AVAILABLE);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(slot.getId())).thenReturn(Optional.of(slot));
        when(trackerRepository.findByDeviceCode("VTK-0001")).thenReturn(Optional.of(tracker));
        when(vehicleRepository.existsOtherByOperationPlanIdAndTrackerDeviceCodeIgnoreCase(
                plan.getId(), "VTK-0001", slot.getId())).thenReturn(true);

        AssignVehicleTrackerRequest req = new AssignVehicleTrackerRequest();
        req.setDeviceCode("vtk-0001");

        assertThatThrownBy(() -> service.assignTracker(plan.getId(), slot.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_TRACKER_ALREADY_ASSIGNED");
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    void assignTracker_whenOrphanedInUse_healsAndAssigns() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        Tracker tracker = new Tracker();
        UUID trackerId = UUID.randomUUID();
        tracker.setId(trackerId);
        tracker.setDeviceCode("VTK-0001");
        tracker.setStatus(TrackerStatus.IN_USE);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(vehicleRepository.findById(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(trackerRepository.findByDeviceCode("VTK-0001")).thenReturn(Optional.of(tracker));
        when(trackerAssignmentRepository.findByDeviceIdAndActiveTrue(trackerId)).thenReturn(Optional.empty());
        when(trackerRepository.findById(trackerId)).thenAnswer(inv -> {
            tracker.setStatus(TrackerStatus.AVAILABLE);
            return Optional.of(tracker);
        });
        when(vehicleRepository.existsOtherByOperationPlanIdAndTrackerDeviceCodeIgnoreCase(
                plan.getId(), "VTK-0001", vehicle.getId())).thenReturn(false);
        when(vehicleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId()))
                .thenReturn(0L);
        lenient().when(trackerAssignmentRepository.findByOperationVehicleIdAndActiveTrue(vehicle.getId()))
                .thenReturn(List.of());

        AssignVehicleTrackerRequest req = new AssignVehicleTrackerRequest();
        req.setDeviceCode("vtk-0001");
        OperationVehicleResponse res = service.assignTracker(plan.getId(), vehicle.getId(), req,
                UUID.randomUUID(), false);

        assertThat(res.trackerDeviceCode()).isEqualTo("VTK-0001");
        verify(trackerService).markAvailableAfterRelease(trackerId);
        verify(resourceAvailabilityService).validateTracker(plan.getId(), "VTK-0001");
    }

    @Test
    void deactivatePlanTrackers_unassignsAllActivePlanAssignments() {
        UUID planId = UUID.randomUUID();
        UUID a1 = UUID.randomUUID();
        UUID a2 = UUID.randomUUID();
        com.ventourkids.features.tracking.entity.TrackerAssignment first =
                com.ventourkids.features.tracking.entity.TrackerAssignment.builder()
                        .id(a1).deviceId(UUID.randomUUID()).operationPlanId(planId).active(true).build();
        com.ventourkids.features.tracking.entity.TrackerAssignment second =
                com.ventourkids.features.tracking.entity.TrackerAssignment.builder()
                        .id(a2).deviceId(UUID.randomUUID()).operationPlanId(planId).active(true).build();
        when(trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(planId))
                .thenReturn(List.of(first, second));

        service.deactivatePlanTrackers(planId);

        verify(trackerAssignmentService).unassignTracker(a1);
        verify(trackerAssignmentService).unassignTracker(a2);
    }

    // OPPLAN-TC-133 — sĩ số xe đọc qua operation_vehicle_rosters active (F2).
    @Test
    void findByPlan_studentCountReadsFromActiveVehicleRosters() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationVehicle vehicle = makeVehicle(plan.getId());
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId()))
                .thenReturn(java.util.List.of(vehicle));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId())).thenReturn(25L);

        var result = service.findByPlan(plan.getId());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).studentCount()).isEqualTo(25);
        verify(vehicleRosterRepository).countByOperationVehicleIdAndActiveTrue(vehicle.getId());
    }

    private BookingRosterStudent mockStudent(UUID planId) {
        BookingRosterStudent student = org.mockito.Mockito.mock(BookingRosterStudent.class);
        UUID id = UUID.randomUUID();
        lenient().when(student.getId()).thenReturn(id);
        lenient().when(student.getOperationPlanId()).thenReturn(planId);
        return student;
    }

    private BookingRosterAccompanying mockAccompanying(UUID planId) {
        BookingRosterAccompanying adult = org.mockito.Mockito.mock(BookingRosterAccompanying.class);
        UUID id = UUID.randomUUID();
        lenient().when(adult.getId()).thenReturn(id);
        lenient().when(adult.getOperationPlanId()).thenReturn(planId);
        return adult;
    }

}
