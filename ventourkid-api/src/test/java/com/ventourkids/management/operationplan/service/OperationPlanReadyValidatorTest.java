package com.ventourkids.management.operationplan.service;

import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskItem;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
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

/**
 * Unit tests per KTBMS-OPPLAN-TDD-002 §Nhóm E — TC-141..146 (READY validator + gates). Rewritten
 * for the operation_groups → operation_vehicles merge (see OperationVehicleRoster): "group"
 * assignment is now tracked as an active row in operation_vehicle_rosters per student, and the
 * unassigned-student count is a single repository query (countUnassignedActiveStudents).
 */
@ExtendWith(MockitoExtension.class)
class OperationPlanReadyValidatorTest {

    @Mock
    private OperationCheckpointRepository checkpointRepository;
    @Mock
    private OperationVehicleRepository vehicleRepository;
    @Mock
    private OperationVehicleRosterRepository vehicleRosterRepository;
    @Mock
    private OperationPlanItemRepository planItemRepository;
    @Mock
    private BookingRosterAccompanyingRepository accompanyingRepository;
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
        validator = new OperationPlanReadyValidator(checkpointRepository, vehicleRepository, vehicleRosterRepository,
                planItemRepository, accompanyingRepository, tourGuideProfileRepository, gateProperties,
                insuranceReadyGate, mealAllergyReadyGate);
        lenient().when(planItemRepository.findByOperationPlanIdOrderBySortOrderAsc(any())).thenReturn(List.of());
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
        plan.setSchoolRosterConfirmedAt(Instant.now());
        plan.setSchoolRosterConfirmationChannel("SCHOOL_ONLINE");
        lenient().when(vehicleRosterRepository.countUnassignedActiveStudents(plan.getId())).thenReturn(0L);
        lenient().when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of());
        lenient().when(accompanyingRepository.countByOperationVehicleIdAndRosterStatus(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any())).thenReturn(0L);
        lenient().when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenReturn(List.of());
        lenient().when(mealAllergyReadyGate.isSatisfied(plan.getId())).thenReturn(true);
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
        assertThat(gate(result, "G11-roster").message()).contains("roster_locked_at");
    }

    @Test
    void check_missingSchoolRosterConfirm_failsG11Roster() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        plan.setSchoolRosterConfirmedAt(null);
        plan.setSchoolRosterConfirmationChannel(null);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G11-roster").passed()).isFalse();
        assertThat(gate(result, "G11-roster").message()).containsIgnoringCase("sĩ số");
    }

    // OPPLAN-TC-142 — còn em chưa xếp xe (không có dòng operation_vehicle_rosters active) → G11-group fail.
    @Test
    void check_studentsWithoutVehicle_failsG11Group() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        when(vehicleRosterRepository.countUnassignedActiveStudents(plan.getId())).thenReturn(3L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G11-group").message()).contains("3");
    }

    // OPPLAN-TC-143 — sức chứa xe < sĩ số học sinh trên xe → G11-vehicle fail.
    @Test
    void check_vehicleCapacityBelowStudentCount_failsG11Vehicle() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setVehicleType("Xe 30 chỗ");
        vehicle.setSeatCapacity(30);
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of(vehicle));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId())).thenReturn(35L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G11-vehicle").passed()).isFalse();
    }

    @Test
    void check_vehicleWithStudentsButNoCapacitySet_failsG11Vehicle() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setVehicleType("Xe 1");
        vehicle.setSeatCapacity(null);
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of(vehicle));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId())).thenReturn(10L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G11-vehicle").passed()).isFalse();
    }

    // OPPLAN-TC-143b — task important=true chưa DONE → G-PREP fail; task thường chưa DONE chỉ warning.
    @Test
    void check_importantPrepTaskNotDone_failsGPrepButRegularOnlyWarns() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationPrepTaskItem important = new OperationPrepTaskItem();
        important.setId(UUID.randomUUID());
        important.setImportant(true);
        important.setStatus(OperationPrepTaskStatus.TODO);
        OperationPrepTaskItem regular = new OperationPrepTaskItem();
        regular.setId(UUID.randomUUID());
        regular.setImportant(false);
        regular.setStatus(OperationPrepTaskStatus.TODO);
        plan.setPrepTasks(List.of(important, regular));

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G-PREP").passed()).isFalse();
        assertThat(result.warnings()).anyMatch(w -> w.contains("1"));
    }

    @Test
    void check_onlyRegularPrepTaskPending_passesGPrepWithWarningOnly() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationPrepTaskItem regular = new OperationPrepTaskItem();
        regular.setId(UUID.randomUUID());
        regular.setImportant(false);
        regular.setStatus(OperationPrepTaskStatus.TODO);
        plan.setPrepTasks(List.of(regular));

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G-PREP").passed()).isTrue();
        assertThat(result.warnings()).isNotEmpty();
    }

    @Test
    void check_livestreamSelectedAudienceWithoutVehicles_failsExecutionGate() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setTourGuideProfileId(UUID.randomUUID());
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId()))
                .thenReturn(List.of(vehicle));

        OperationPlanItem item = new OperationPlanItem();
        item.setId(UUID.randomUUID());
        item.setOperationPlanId(plan.getId());
        item.setItemKind("LIVESTREAM");
        item.setTitle("Live tại bảo tàng");
        item.setAnchorCheckpointId(UUID.randomUUID());
        item.setOperationVehicleId(vehicle.getId());
        item.setPlannedStart(Instant.now());
        item.setConfig("{\"audienceScope\":\"SELECTED_VEHICLES\",\"audienceVehicleIds\":[]}");
        when(planItemRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenReturn(List.of(item));

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G-EXECUTION-ITEMS").passed()).isFalse();
        assertThat(gate(result, "G-EXECUTION-ITEMS").message())
                .contains("audience vehicles");
    }

    // OPPLAN-TC-144 — checkpoint thiếu lat/long → G-COORD fail when enabled (default on).
    @Test
    void check_coordinateGateEnabledByDefault_missingLatLng_fails() {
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
    void check_coordinateGateDisabled_alwaysPasses() {
        gateProperties.setCoordinateEnabled(false);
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
        assertThat(gate(result, "G16-insurance").message())
                .isEqualTo("Chưa có file bảo hiểm được TM xác nhận (VERIFIED).");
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
