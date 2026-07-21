package com.ventourkids.management.operationplan.service;

import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationGroup;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationPrepTask;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationGroupRepository;
import com.ventourkids.management.operationplan.repository.OperationPrepTaskRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** Unit tests per KTBMS-OPPLAN-TDD-002 §Nhóm E — TC-141..146 (READY validator + gates). */
@ExtendWith(MockitoExtension.class)
class OperationPlanReadyValidatorTest {

    @Mock
    private OperationCheckpointRepository checkpointRepository;
    @Mock
    private OperationVehicleRepository vehicleRepository;
    @Mock
    private OperationGroupRepository groupRepository;
    @Mock
    private OperationPrepTaskRepository prepTaskRepository;
    @Mock
    private BookingRosterStudentRepository rosterStudentRepository;
    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock
    private InsuranceReadyGate insuranceReadyGate;
    @Mock
    private MealAllergyReadyGate mealAllergyReadyGate;

    private OperationReadyGateProperties gateProperties;
    private OperationPlanReadyValidator validator;

    @BeforeEach
    void setUp() {
        gateProperties = new OperationReadyGateProperties();
        validator = new OperationPlanReadyValidator(checkpointRepository, vehicleRepository, groupRepository,
                prepTaskRepository, rosterStudentRepository, tourGuideProfileRepository, gateProperties,
                insuranceReadyGate, mealAllergyReadyGate);
    }

    private OperationPlan makePlan() {
        OperationPlan plan = new OperationPlan();
        plan.setId(UUID.randomUUID());
        plan.setPlannedDate(LocalDate.of(2026, 9, 1));
        plan.setStatus(OperationPlanStatus.APPROVED);
        return plan;
    }

    /** Stub mọi nguồn gate về trạng thái "đã đủ điều kiện" — test override từng gate cần fail. */
    private void stubAllPassing(OperationPlan plan) {
        plan.setRosterLockedAt(Instant.now());
        lenient().when(rosterStudentRepository.countByOperationPlan_IdAndRosterStatusAndOperationGroupIsNull(
                plan.getId(), RosterStatus.ACTIVE)).thenReturn(0L);
        lenient().when(groupRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of());
        lenient().when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of());
        lenient().when(prepTaskRepository.findByOperationPlanIdAndImportantTrueAndStatusNotIn(any(), any()))
                .thenReturn(List.of());
        lenient().when(prepTaskRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of());
        lenient().when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenReturn(List.of());
    }

    // OPPLAN-TC-146 — đủ mọi gate → ready=true.
    @Test
    void check_whenAllGatesSatisfied_returnsReady() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isTrue();
        assertThat(result.gates()).allMatch(g -> g.passed());
    }

    // OPPLAN-TC-141 — thiếu roster_locked_at → G11-roster fail.
    @Test
    void check_missingRosterLock_failsG11Roster() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        plan.setRosterLockedAt(null);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G11-roster").passed()).isFalse();
    }

    // OPPLAN-TC-142 — còn em chưa xếp nhóm → G11-group fail.
    @Test
    void check_studentsWithoutGroup_failsG11Group() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        when(rosterStudentRepository.countByOperationPlan_IdAndRosterStatusAndOperationGroupIsNull(
                plan.getId(), RosterStatus.ACTIVE)).thenReturn(3L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G11-group").message()).contains("3");
    }

    // OPPLAN-TC-143 — sức chứa xe < sĩ số nhóm → G11-vehicle fail.
    @Test
    void check_vehicleCapacityBelowGroupSize_failsG11Vehicle() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationGroup group = new OperationGroup();
        group.setId(UUID.randomUUID());
        group.setName("Nhóm 1");
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setSeatCapacity(30);
        group.setOperationVehicleId(vehicle.getId());
        when(groupRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of(group));
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of(vehicle));
        when(rosterStudentRepository.countByOperationGroup_IdAndRosterStatus(group.getId(), RosterStatus.ACTIVE))
                .thenReturn(35L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G11-vehicle").passed()).isFalse();
    }

    @Test
    void check_groupWithoutVehicle_failsG11Vehicle() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationGroup group = new OperationGroup();
        group.setId(UUID.randomUUID());
        group.setName("Nhóm 1");
        group.setOperationVehicleId(null);
        when(groupRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of(group));
        when(rosterStudentRepository.countByOperationGroup_IdAndRosterStatus(group.getId(), RosterStatus.ACTIVE))
                .thenReturn(10L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G11-vehicle").passed()).isFalse();
    }

    // OPPLAN-TC-143b — task important=true chưa DONE → G-PREP fail; task thường chưa DONE chỉ warning.
    @Test
    void check_importantPrepTaskNotDone_failsGPrepButRegularOnlyWarns() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationPrepTask important = new OperationPrepTask();
        important.setId(UUID.randomUUID());
        important.setImportant(true);
        important.setStatus(OperationPrepTaskStatus.TODO);
        OperationPrepTask regular = new OperationPrepTask();
        regular.setId(UUID.randomUUID());
        regular.setImportant(false);
        regular.setStatus(OperationPrepTaskStatus.TODO);
        when(prepTaskRepository.findByOperationPlanIdAndImportantTrueAndStatusNotIn(any(), any()))
                .thenReturn(List.of(important));
        when(prepTaskRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId()))
                .thenReturn(List.of(important, regular));

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G-PREP").passed()).isFalse();
        assertThat(result.warnings()).anyMatch(w -> w.contains("1"));
    }

    @Test
    void check_onlyRegularPrepTaskPending_passesGPrepWithWarningOnly() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationPrepTask regular = new OperationPrepTask();
        regular.setId(UUID.randomUUID());
        regular.setImportant(false);
        regular.setStatus(OperationPrepTaskStatus.TODO);
        when(prepTaskRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of(regular));

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G-PREP").passed()).isTrue();
        assertThat(result.warnings()).isNotEmpty();
    }

    // OPPLAN-TC-144 — checkpoint thiếu lat/long → G-COORD fail (CHỈ khi coordinateEnabled=true).
    @Test
    void check_coordinateGateEnabled_missingLatLng_fails() {
        gateProperties.setCoordinateEnabled(true);
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationCheckpoint cp = new OperationCheckpoint();
        cp.setId(UUID.randomUUID());
        cp.setLatitude(null);
        cp.setLongitude(null);
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId())).thenReturn(List.of(cp));

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G-COORD").passed()).isFalse();
    }

    @Test
    void check_coordinateGateDisabledByDefault_alwaysPasses() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationCheckpoint cp = new OperationCheckpoint();
        cp.setId(UUID.randomUUID());
        cp.setLatitude(null);
        cp.setLongitude(null);
        lenient().when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenReturn(List.of(cp));

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G-COORD").passed()).isTrue();
    }

    // OPPLAN-TC-145 — gate bảo hiểm/bữa ăn gọi qua interface khi bật; feature-flag off → không chặn.
    @Test
    void check_insuranceGateEnabled_delegatesToInterface() {
        gateProperties.setInsuranceEnabled(true);
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        when(insuranceReadyGate.isSatisfied(plan.getId(), plan.getPlannedDate())).thenReturn(false);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G16-insurance").passed()).isFalse();
    }

    @Test
    void check_insuranceGateDisabledByDefault_neverCallsInterface() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G16-insurance").passed()).isTrue();
        org.mockito.Mockito.verifyNoInteractions(insuranceReadyGate);
    }

    @Test
    void check_mealAllergyGateEnabled_delegatesToInterface() {
        gateProperties.setMealAllergyEnabled(true);
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        when(mealAllergyReadyGate.isSatisfied(plan.getId())).thenReturn(false);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G17-meal").passed()).isFalse();
    }

    private com.ventourkids.management.operationplan.dto.ReadyGateResult gate(ReadyCheckResponse response,
            String code) {
        return response.gates().stream().filter(g -> g.code().equals(code)).findFirst()
                .orElseThrow(() -> new AssertionError("Gate not found: " + code));
    }
}
