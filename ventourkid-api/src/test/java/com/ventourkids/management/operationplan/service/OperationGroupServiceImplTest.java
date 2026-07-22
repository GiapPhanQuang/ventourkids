package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.gpsdevice.entity.Tracker;
import com.ventourkids.management.gpsdevice.entity.TrackerStatus;
import com.ventourkids.management.gpsdevice.repository.TrackerRepository;
import com.ventourkids.management.operationplan.dto.AssignGroupGuideRequest;
import com.ventourkids.management.operationplan.dto.AssignStudentGroupRequest;
import com.ventourkids.management.operationplan.dto.CreateOperationGroupRequest;
import com.ventourkids.management.operationplan.dto.OperationGroupResponse;
import com.ventourkids.management.operationplan.entity.OperationGroup;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationGroupRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
 * Unit tests per KTBMS-OPPLAN-TDD-002 §Nhóm D (TC-131/132/133) + TC-115 (BR-36, chung guard cho
 * group/vehicle/checkpoint — test 1 lần ở đây, xem OperationVehicleServiceImpl/OperationPlanServiceImpl
 * dùng cùng LOCKED_STATUSES cho vehicle/checkpoint).
 */
@ExtendWith(MockitoExtension.class)
class OperationGroupServiceImplTest {

    @Mock
    private OperationGroupRepository groupRepository;
    @Mock
    private OperationPlanRepository planRepository;
    @Mock
    private OperationVehicleRepository vehicleRepository;
    @Mock
    private OperationVehicleRosterRepository vehicleRosterRepository;
    @Mock
    private BookingRosterStudentRepository rosterStudentRepository;
    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock
    private TrackerRepository trackerRepository;

    private OperationGroupService service;

    @BeforeEach
    void setUp() {
        service = new OperationGroupServiceImpl(groupRepository, planRepository, vehicleRepository,
                vehicleRosterRepository, rosterStudentRepository, tourGuideProfileRepository, trackerRepository);
    }

    private OperationPlan makePlan(OperationPlanStatus status) {
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setStatus(status);
        return plan;
    }

    private OperationGroup makeGroup(UUID planId) {
        OperationGroup group = new OperationGroup();
        group.setId(UUID.randomUUID());
        group.setOperationPlanId(planId);
        group.setName("Nhóm 1");
        return group;
    }

    // TC-115 — sửa nhóm khi READY mà không phải TM/Admin → OPPLAN_LOCKED_CHANGE_FORBIDDEN (BR-36).
    @Test
    void create_whenPlanReadyAndActorNotManager_throwsLockedChangeForbidden() {
        OperationPlan plan = makePlan(OperationPlanStatus.READY);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        CreateOperationGroupRequest req = new CreateOperationGroupRequest();
        req.setName("Nhóm 1");

        assertThatThrownBy(() -> service.create(plan.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "OPPLAN_LOCKED_CHANGE_FORBIDDEN");
        verify(groupRepository, never()).save(any());
    }

    @Test
    void create_whenPlanReadyButActorIsManager_allowsAuthorizedOverride() {
        OperationPlan plan = makePlan(OperationPlanStatus.READY);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(groupRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(any()))
                .thenReturn(0L);

        CreateOperationGroupRequest req = new CreateOperationGroupRequest();
        req.setName("Nhóm 1");

        OperationGroupResponse res = service.create(plan.getId(), req, UUID.randomUUID(), true);

        assertThat(res.name()).isEqualTo("Nhóm 1");
    }

    @Test
    void create_whenPlanPlanning_allowsAnyActor() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(groupRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(any()))
                .thenReturn(0L);

        CreateOperationGroupRequest req = new CreateOperationGroupRequest();
        req.setName("Nhóm 1");

        OperationGroupResponse res = service.create(plan.getId(), req, UUID.randomUUID(), false);

        assertThat(res.name()).isEqualTo("Nhóm 1");
    }

    // OPPLAN-TC-131 — xếp em vào nhóm: gán xe của nhóm qua operation_vehicle_rosters.
    @Test
    void assignStudent_setsOperationGroupOnRosterRow() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationGroup group = makeGroup(plan.getId());
        UUID vehicleId = UUID.randomUUID();
        group.setOperationVehicleId(vehicleId);
        BookingRosterStudent student = mockStudent(plan.getId());
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        when(rosterStudentRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(vehicleRosterRepository.findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(
                plan.getId(), student.getId())).thenReturn(Optional.empty());
        when(vehicleRosterRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AssignStudentGroupRequest req = new AssignStudentGroupRequest();
        req.setOperationGroupId(group.getId());
        service.assignStudent(plan.getId(), student.getId(), req, UUID.randomUUID(), false);

        ArgumentCaptor<OperationVehicleRoster> captor = ArgumentCaptor.forClass(OperationVehicleRoster.class);
        verify(vehicleRosterRepository).save(captor.capture());
        assertThat(captor.getValue().getOperationVehicleId()).isEqualTo(vehicleId);
        assertThat(captor.getValue().getRosterStudentId()).isEqualTo(student.getId());
    }

    @Test
    void assignStudent_nullGroupId_removesFromGroup() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        BookingRosterStudent student = mockStudent(plan.getId());
        OperationVehicleRoster existing = new OperationVehicleRoster(
                plan.getId(), UUID.randomUUID(), student.getId(), UUID.randomUUID());
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(rosterStudentRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(vehicleRosterRepository.findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(
                plan.getId(), student.getId())).thenReturn(Optional.of(existing));

        AssignStudentGroupRequest req = new AssignStudentGroupRequest();
        req.setOperationGroupId(null);
        service.assignStudent(plan.getId(), student.getId(), req, UUID.randomUUID(), false);

        verify(vehicleRosterRepository).save(existing);
        assertThat(existing.isActive()).isFalse();
        verify(groupRepository, never()).findById(any());
    }

    // OPPLAN-TC-132 — gán HDV INACTIVE → chặn TGD_GUIDE_NOT_ACTIVE.
    @Test
    void assignGuide_whenGuideInactive_throwsNotActive() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationGroup group = makeGroup(plan.getId());
        TourGuideProfile inactiveGuide = new TourGuideProfile();
        inactiveGuide.setId(UUID.randomUUID());
        inactiveGuide.setStatus(TourGuideStatus.INACTIVE);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        when(tourGuideProfileRepository.findById(inactiveGuide.getId())).thenReturn(Optional.of(inactiveGuide));

        AssignGroupGuideRequest req = new AssignGroupGuideRequest();
        req.setTourGuideProfileId(inactiveGuide.getId());

        assertThatThrownBy(() -> service.assignGuide(plan.getId(), group.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "TGD_GUIDE_NOT_ACTIVE");
        verify(groupRepository, never()).save(any());
    }

    @Test
    void assignGuide_whenGuideActive_assigns() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationGroup group = makeGroup(plan.getId());
        TourGuideProfile activeGuide = new TourGuideProfile();
        activeGuide.setId(UUID.randomUUID());
        activeGuide.setStatus(TourGuideStatus.ACTIVE);
        Account account = new Account();
        account.setFullName("Trần Văn B");
        activeGuide.setAccount(account);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        when(tourGuideProfileRepository.findById(activeGuide.getId())).thenReturn(Optional.of(activeGuide));
        when(groupRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(any()))
                .thenReturn(0L);

        AssignGroupGuideRequest req = new AssignGroupGuideRequest();
        req.setTourGuideProfileId(activeGuide.getId());
        OperationGroupResponse res = service.assignGuide(plan.getId(), group.getId(), req, UUID.randomUUID(), false);

        assertThat(res.tourGuideProfileId()).isEqualTo(activeGuide.getId());
        assertThat(res.tourGuideFullName()).isEqualTo("Trần Văn B");
    }

    // Gán tracker không AVAILABLE → chặn (mirror TC-132 cho R3).
    @Test
    void assignTracker_whenNotAvailable_throws() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationGroup group = makeGroup(plan.getId());
        Tracker tracker = new Tracker();
        tracker.setDeviceCode("VTK-0001");
        tracker.setStatus(TrackerStatus.MAINTENANCE);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        when(trackerRepository.findByDeviceCode("VTK-0001")).thenReturn(Optional.of(tracker));

        com.ventourkids.management.operationplan.dto.AssignGroupTrackerRequest req =
                new com.ventourkids.management.operationplan.dto.AssignGroupTrackerRequest();
        req.setDeviceCode("vtk-0001");

        assertThatThrownBy(() -> service.assignTracker(plan.getId(), group.getId(), req, UUID.randomUUID(), false))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("code", "TRK_DEVICE_NOT_AVAILABLE");
    }

    // OPPLAN-TC-133 — sĩ số nhóm đọc qua operation_vehicle_rosters theo xe của nhóm.
    @Test
    void findByPlan_studentCountReadsFromRosterByGroupAndActiveStatus() {
        OperationPlan plan = makePlan(OperationPlanStatus.PLANNING);
        OperationGroup group = makeGroup(plan.getId());
        UUID vehicleId = UUID.randomUUID();
        group.setOperationVehicleId(vehicleId);
        when(groupRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(java.util.List.of(group));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicleId)).thenReturn(25L);

        var result = service.findByPlan(plan.getId());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).studentCount()).isEqualTo(25);
        verify(vehicleRosterRepository).countByOperationVehicleIdAndActiveTrue(vehicleId);
    }

    private BookingRosterStudent mockStudent(UUID planId) {
        BookingRosterStudent student = org.mockito.Mockito.mock(BookingRosterStudent.class);
        UUID id = UUID.randomUUID();
        lenient().when(student.getId()).thenReturn(id);
        lenient().when(student.getOperationPlanId()).thenReturn(planId);
        return student;
    }
}
