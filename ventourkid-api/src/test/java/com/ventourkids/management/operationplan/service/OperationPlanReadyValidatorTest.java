package com.ventourkids.management.operationplan.service;

import com.ventourkids.features.facevector.service.FaceEnrollmentStatusQuery;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.dto.GuideAssignmentCoverage;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.InsuranceDocument;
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
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Unit tests per KTBMS-OPPLAN-TDD-002 §Nhóm E — TC-141..146 (READY validator + gates).
 * Empty roster / empty prep / empty vehicles must NOT vacuously pass.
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
    private BookingRosterStudentRepository bookingRosterStudentRepository;
    @Mock
    private TourGuideProfileRepository tourGuideProfileRepository;
    @Mock
    private GuideAssignmentCoverageService guideAssignmentCoverageService;
    @Mock
    private InsuranceReadyGate insuranceReadyGate;
    @Mock
    private MealAllergyReadyGate mealAllergyReadyGate;
    @Mock
    private FaceEnrollmentStatusQuery faceEnrollmentStatusQuery;
    @Mock
    private JdbcTemplate jdbcTemplate;

    private OperationReadyGateProperties gateProperties;
    private OperationPlanReadyValidator validator;
    private UUID guideProfileId;
    private UUID vehicleId;

    @BeforeEach
    void setUp() {
        gateProperties = new OperationReadyGateProperties();
        validator = new OperationPlanReadyValidator(
                checkpointRepository,
                vehicleRepository,
                vehicleRosterRepository,
                planItemRepository,
                accompanyingRepository,
                bookingRosterStudentRepository,
                guideAssignmentCoverageService,
                gateProperties,
                insuranceReadyGate,
                mealAllergyReadyGate,
                faceEnrollmentStatusQuery,
                jdbcTemplate);
        guideProfileId = UUID.randomUUID();
        vehicleId = UUID.randomUUID();
        lenient().when(faceEnrollmentStatusQuery.countEnrolledActive(any())).thenReturn(0L);
        lenient().when(jdbcTemplate.queryForObject(any(String.class), eq(Long.class), any()))
                .thenReturn(0L);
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

        OperationPrepTaskItem important = new OperationPrepTaskItem();
        important.setId(UUID.randomUUID());
        important.setImportant(true);
        important.setStatus(OperationPrepTaskStatus.DONE);
        plan.setPrepTasks(List.of(important));

        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setVehicleType("Xe 45 chỗ");
        vehicle.setSeatCapacity(45);
        vehicle.setTourGuideProfileId(guideProfileId);
        vehicle.setTrackerDeviceCode("VTK-0001");

        OperationCheckpoint checkpoint = new OperationCheckpoint();
        checkpoint.setId(UUID.randomUUID());
        checkpoint.setLatitude(21.02);
        checkpoint.setLongitude(105.84);

        OperationPlanItem attendance = new OperationPlanItem();
        attendance.setId(UUID.randomUUID());
        attendance.setTitle("Đón lên xe");
        attendance.setItemKind("ATTENDANCE");
        attendance.setRequired(true);
        attendance.setAnchorCheckpointId(checkpoint.getId());
        attendance.setPlannedStart(Instant.now());

        TourGuideProfile guide = new TourGuideProfile();
        guide.setId(guideProfileId);
        guide.setStatus(TourGuideStatus.ACTIVE);

        lenient().when(bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(
                plan.getId(), RosterStatus.ACTIVE)).thenReturn(10L);
        lenient().when(vehicleRosterRepository.countUnassignedActiveStudents(plan.getId())).thenReturn(0L);
        lenient().when(vehicleRosterRepository.countByOperationPlanIdAndActiveTrue(plan.getId())).thenReturn(10L);
        lenient().when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId()))
                .thenReturn(List.of(vehicle));
        lenient().when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicleId)).thenReturn(10L);
        lenient().when(accompanyingRepository.countByOperationVehicleIdAndRosterStatus(any(), any()))
                .thenReturn(0L);
        lenient().when(tourGuideProfileRepository.findById(guideProfileId)).thenReturn(Optional.of(guide));
        lenient().when(guideAssignmentCoverageService.evaluate(plan)).thenReturn(
                new GuideAssignmentCoverage(1, 1, 0, List.of(), List.of(), List.of()));
        lenient().when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenReturn(List.of(checkpoint));
        lenient().when(planItemRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenReturn(List.of(attendance));
        lenient().when(mealAllergyReadyGate.isSatisfied(plan.getId())).thenReturn(true);
    }

    @Test
    void check_whenAllGatesSatisfied_returnsReady() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isTrue();
        assertThat(result.gates()).allMatch(g -> g.passed());
    }

    @Test
    void check_emptyActiveRoster_failsAssignmentCapacityGuideAndMeal() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        when(bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(
                plan.getId(), RosterStatus.ACTIVE)).thenReturn(0L);
        lenient().when(vehicleRosterRepository.countByOperationPlanIdAndActiveTrue(plan.getId())).thenReturn(0L);
        lenient().when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicleId)).thenReturn(0L);
        when(guideAssignmentCoverageService.evaluate(plan)).thenReturn(new GuideAssignmentCoverage(
                0, 0, 0, List.of(), List.of(),
                List.of("Chưa có học sinh ACTIVE để kiểm tra hướng dẫn viên.")));
        gateProperties.setMealAllergyEnabled(true);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G11-group").passed()).isFalse();
        assertThat(gate(result, "G11-vehicle").passed()).isFalse();
        assertThat(gate(result, "G11-guide").passed()).isFalse();
        assertThat(gate(result, "G11-tracker").passed()).isFalse();
        assertThat(gate(result, "G17-meal").passed()).isFalse();
    }

    @Test
    void check_vehicleCapacityBelowStudentCount_failsG11Vehicle() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setVehicleType("Xe 30 chỗ");
        vehicle.setSeatCapacity(30);
        vehicle.setTourGuideProfileId(guideProfileId);
        vehicle.setTrackerDeviceCode("VTK-0001");
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of(vehicle));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicleId)).thenReturn(35L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G11-vehicle").passed()).isFalse();
    }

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

    @Test
    void check_studentsWithoutVehicle_failsG11Group() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        when(vehicleRosterRepository.countUnassignedActiveStudents(plan.getId())).thenReturn(3L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G11-group").message()).contains("3");
    }

    @Test
    void check_vehicleWithStudentsButNoCapacitySet_failsG11Vehicle() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setVehicleType("Xe 1");
        vehicle.setSeatCapacity(null);
        vehicle.setTourGuideProfileId(guideProfileId);
        vehicle.setTrackerDeviceCode("VTK-0001");
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of(vehicle));
        when(vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicleId)).thenReturn(10L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G11-vehicle").passed()).isFalse();
    }

    @Test
    void check_loadedVehicleWithoutTracker_failsG11Tracker() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setVehicleType("Xe 45 chỗ");
        vehicle.setSeatCapacity(45);
        vehicle.setTourGuideProfileId(guideProfileId);
        vehicle.setTrackerDeviceCode(null);
        when(vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId())).thenReturn(List.of(vehicle));

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G11-tracker").passed()).isFalse();
        assertThat(gate(result, "G11-tracker").message()).containsIgnoringCase("GPS");
    }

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
    void check_onlyRegularPrepTaskPending_failsBecauseNoImportantTask() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationPrepTaskItem regular = new OperationPrepTaskItem();
        regular.setId(UUID.randomUUID());
        regular.setImportant(false);
        regular.setStatus(OperationPrepTaskStatus.TODO);
        plan.setPrepTasks(List.of(regular));

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G-PREP").passed()).isFalse();
        assertThat(gate(result, "G-PREP").message()).containsIgnoringCase("quan trọng");
    }

    @Test
    void check_livestreamSelectedAudienceWithoutVehicles_failsExecutionGate() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setId(vehicleId);
        vehicle.setVehicleType("Xe 45 chỗ");
        vehicle.setSeatCapacity(45);
        vehicle.setTourGuideProfileId(guideProfileId);
        vehicle.setTrackerDeviceCode("VTK-0001");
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
        item.setLivestreamConfig("{\"audienceScope\":\"SELECTED_VEHICLES\",\"audienceVehicleIds\":[]}");
        when(planItemRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()))
                .thenReturn(List.of(item));

        ReadyCheckResponse result = validator.check(plan);

        assertThat(gate(result, "G-EXECUTION-ITEMS").passed()).isFalse();
        assertThat(gate(result, "G-EXECUTION-ITEMS").message())
                .contains("chưa chọn xe đối tượng livestream");
    }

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

    @Test
    void check_insuranceGateEnabled_delegatesToInterface() {
        gateProperties.setInsuranceEnabled(true);
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        when(insuranceReadyGate.isSatisfied(eq(plan.getId()), eq(plan.getPlannedDate()))).thenReturn(false);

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
    void checkForReviewSubmission_requiresUploadedInsuranceButNotManagerVerification() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);

        ReadyCheckResponse missingUpload = validator.checkForReviewSubmission(plan);

        assertThat(gate(missingUpload, "G16-insurance").passed()).isFalse();
        InsuranceDocument uploaded = new InsuranceDocument();
        uploaded.setDocumentId(UUID.randomUUID());
        plan.setInsuranceDocuments(List.of(uploaded));

        ReadyCheckResponse uploadedCheck = validator.checkForReviewSubmission(plan);

        assertThat(gate(uploadedCheck, "G16-insurance").passed()).isTrue();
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

    @Test
    void check_enrichesNextActionAndSoftSignals() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        plan.setRosterLockedAt(null);
        when(faceEnrollmentStatusQuery.countEnrolledActive(plan.getId())).thenReturn(3L);
        when(jdbcTemplate.queryForObject(any(String.class), eq(Long.class), any()))
                .thenReturn(0L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(result.nextAction()).isNotNull();
        assertThat(result.nextAction().code()).isEqualTo("G11-roster");
        assertThat(result.nextAction().fixTab()).isEqualTo("Danh sách");
        assertThat(result.nextAction().stage()).isEqualTo("ROSTER");
        assertThat(result.softSignals()).extracting(com.ventourkids.management.operationplan.dto.ReadySoftSignal::code)
                .contains("FACE_ENROLLMENT")
                .doesNotContain("CONSENT_PENDING");
        assertThat(gate(result, "G-CONSENT").passed()).isTrue();
    }

    @Test
    void check_consentGateFails_whenActiveStudentsLackFaceAuthRecord() {
        OperationPlan plan = makePlan();
        stubAllPassing(plan);
        when(jdbcTemplate.queryForObject(any(String.class), eq(Long.class), any()))
                .thenReturn(4L);

        ReadyCheckResponse result = validator.check(plan);

        assertThat(result.ready()).isFalse();
        assertThat(gate(result, "G-CONSENT").passed()).isFalse();
        assertThat(gate(result, "G-CONSENT").fixTab()).isEqualTo("Đồng thuận");
        assertThat(gate(result, "G-CONSENT").message())
                .isEqualTo("4 học sinh chưa có phản hồi khuôn mặt (còn trong hạn đồng thuận).");
        assertThat(result.softSignals()).extracting(com.ventourkids.management.operationplan.dto.ReadySoftSignal::code)
                .doesNotContain("CONSENT_PENDING");
    }

    private com.ventourkids.management.operationplan.dto.ReadyGateResult gate(ReadyCheckResponse response,
            String code) {
        return response.gates().stream().filter(g -> g.code().equals(code)).findFirst()
                .orElseThrow(() -> new AssertionError("Gate not found: " + code));
    }
}
