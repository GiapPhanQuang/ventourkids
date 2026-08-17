package com.ventourkids.management.operationplan.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.ventourkids.features.facevector.service.FaceEnrollmentStatusQuery;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.dto.ReadyGateResult;
import com.ventourkids.management.operationplan.dto.ReadySoftSignal;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskItem;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * READY validator (EDS-002 §6). Every hard gate must pass for {@code ready=true}; a task that is
 * merely "not important" left un-DONE only produces a warning (not in {@code gates}, doesn't block).
 * G16/G17/G-COORD are skipped entirely (treated as passed) while their
 * {@link OperationReadyGateProperties} flag is off — see EDS-000 §9.3 "degrade graceful".
 *
 * <p>Progress Hub enrichment: each gate carries stage/fixTab/priority; softSignals cover face
 * enrollment without blocking READY. G-CONSENT requires a FACE auth record, or the consent
 * package deadline must already have passed (auto-decline / treated as declined).
 */
@Component
public class OperationPlanReadyValidator {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Set<String> LIVESTREAM_AUDIENCE_SCOPES =
            Set.of("VEHICLE", "TOUR", "ALL_TOUR", "SELECTED_VEHICLES");

    private final OperationCheckpointRepository checkpointRepository;
    private final OperationVehicleRepository vehicleRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final OperationPlanItemRepository planItemRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final GuideAssignmentCoverageService guideAssignmentCoverageService;
    private final OperationReadyGateProperties gateProperties;
    private final InsuranceReadyGate insuranceReadyGate;
    private final MealAllergyReadyGate mealAllergyReadyGate;
    private final FaceEnrollmentStatusQuery faceEnrollmentStatusQuery;
    private final JdbcTemplate jdbcTemplate;

    public OperationPlanReadyValidator(OperationCheckpointRepository checkpointRepository,
            OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            OperationPlanItemRepository planItemRepository,
            BookingRosterAccompanyingRepository accompanyingRepository,
            BookingRosterStudentRepository bookingRosterStudentRepository,
            GuideAssignmentCoverageService guideAssignmentCoverageService,
            OperationReadyGateProperties gateProperties,
            InsuranceReadyGate insuranceReadyGate,
            MealAllergyReadyGate mealAllergyReadyGate,
            FaceEnrollmentStatusQuery faceEnrollmentStatusQuery,
            JdbcTemplate jdbcTemplate) {
        this.checkpointRepository = checkpointRepository;
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.planItemRepository = planItemRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.guideAssignmentCoverageService = guideAssignmentCoverageService;
        this.gateProperties = gateProperties;
        this.insuranceReadyGate = insuranceReadyGate;
        this.mealAllergyReadyGate = mealAllergyReadyGate;
        this.faceEnrollmentStatusQuery = faceEnrollmentStatusQuery;
        this.jdbcTemplate = jdbcTemplate;
    }

    private long countActiveStudents(UUID planId) {
        return bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(
                planId, RosterStatus.ACTIVE);
    }

    private long countAssignedStudents(UUID planId) {
        return vehicleRosterRepository.countByOperationPlanIdAndActiveTrue(planId);
    }

    public ReadyCheckResponse check(OperationPlan plan) {
        return check(plan, false);
    }

    /**
     * Checks the prerequisites before an operator submits a plan to the Tour Manager.
     * Insurance is intentionally only required to be uploaded at this stage; the manager's
     * approval is the verification decision and is enforced by the normal READY check later.
     */
    public ReadyCheckResponse checkForReviewSubmission(OperationPlan plan) {
        return check(plan, true);
    }

    private ReadyCheckResponse check(OperationPlan plan, boolean submittingForReview) {
        List<ReadyGateResult> gates = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        gates.add(checkRoster(plan));
        gates.add(checkVehicleAssignment(plan));
        gates.add(checkVehicleCapacity(plan));
        gates.add(checkPrepTasks(plan, warnings));
        gates.add(checkGuideAssignment(plan));
        gates.add(checkTrackerAssignment(plan));
        gates.add(checkCoordinates(plan));
        gates.add(submittingForReview ? checkInsuranceUploaded(plan) : checkInsurance(plan));
        gates.add(checkMealAllergy(plan));
        gates.add(checkExecutionItems(plan));
        gates.add(checkConsent(plan));

        return ReadyCheckResponse.of(gates, warnings, softSignals(plan));
    }

    private List<ReadySoftSignal> softSignals(OperationPlan plan) {
        List<ReadySoftSignal> signals = new ArrayList<>();
        long active = countActiveStudents(plan.getId());
        if (active > 0) {
            long enrolled = faceEnrollmentStatusQuery.countEnrolledActive(plan.getId());
            long faceMissing = Math.max(0, active - enrolled);
            if (faceMissing > 0) {
                signals.add(new ReadySoftSignal(
                        "FACE_ENROLLMENT",
                        faceMissing + " học sinh còn thiếu dữ liệu khuôn mặt (không chặn READY).",
                        faceMissing,
                        active,
                        "Đồng thuận"));
            }
        }
        return signals;
    }

    /**
     * Hard gate: every ACTIVE student needs an active FACE_ATTENDANCE record, OR the plan's
     * consent package deadline must already have passed (treated as declined pending/after job).
     */
    private ReadyGateResult checkConsent(OperationPlan plan) {
        long missing = countConsentUnresolved(plan.getId());
        boolean passed = missing == 0;
        return ReadyGateResult.of("G-CONSENT", passed,
                passed ? null : missing + " học sinh chưa có phản hồi khuôn mặt (còn trong hạn đồng thuận).");
    }

    private long countConsentUnresolved(UUID planId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM booking_roster_students brs
                JOIN operation_plans op ON op.id = brs.operation_plan_id
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND NOT EXISTS (
                    SELECT 1
                    FROM authorization_records ar
                    WHERE ar.operation_plan_id = brs.operation_plan_id
                      AND ar.roster_student_id = brs.id
                      AND ar.scope = 'FACE_ATTENDANCE'
                      AND ar.superseded_at IS NULL
                  )
                  AND NOT (
                      op.parent_consent_package IS NOT NULL
                      AND jsonb_exists(op.parent_consent_package, 'deadlineAt')
                      AND CASE
                            WHEN jsonb_typeof(op.parent_consent_package -> 'deadlineAt') = 'string'
                                THEN NULLIF(op.parent_consent_package ->> 'deadlineAt', '')::timestamptz
                            WHEN jsonb_typeof(op.parent_consent_package -> 'deadlineAt') = 'number'
                                THEN to_timestamp((op.parent_consent_package ->> 'deadlineAt')::double precision)
                            ELSE NULL
                          END < now()
                  )
                """, Long.class, planId);
        return count == null ? 0L : count;
    }

    private ReadyGateResult checkRoster(OperationPlan plan) {
        boolean confirmed = plan.getSchoolRosterConfirmedAt() != null;
        boolean locked = plan.getRosterLockedAt() != null;
        if (confirmed && locked) {
            return ReadyGateResult.of("G11-roster", true, null);
        }
        if (!confirmed && !locked) {
            return ReadyGateResult.of("G11-roster", false,
                    "Chưa xác nhận sĩ số (BR-55) và chưa chốt danh sách (roster_locked_at).");
        }
        if (!confirmed) {
            return ReadyGateResult.of("G11-roster", false,
                    "Sĩ số chưa được trường xác nhận (hoặc Ops xác nhận hộ qua ĐT).");
        }
        return ReadyGateResult.of("G11-roster", false,
                "Danh sách học sinh chưa được chốt (roster_locked_at trống).");
    }

    private ReadyGateResult checkVehicleAssignment(OperationPlan plan) {
        long activeStudents = countActiveStudents(plan.getId());
        if (activeStudents == 0) {
            return ReadyGateResult.of("G11-group", false,
                    "Chưa có học sinh ACTIVE trên danh sách.");
        }
        long unassigned = vehicleRosterRepository.countUnassignedActiveStudents(plan.getId());
        boolean passed = unassigned == 0;
        return ReadyGateResult.of("G11-group", passed,
                passed ? null : unassigned + " học sinh chưa được xếp vào xe nào.");
    }

    private ReadyGateResult checkVehicleCapacity(OperationPlan plan) {
        List<OperationVehicle> vehicles = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        if (vehicles.isEmpty()) {
            return ReadyGateResult.of("G11-vehicle", false, "Chưa có xe trên kế hoạch vận hành.");
        }
        if (countActiveStudents(plan.getId()) == 0) {
            return ReadyGateResult.of("G11-vehicle", false,
                    "Chưa có học sinh ACTIVE để kiểm tra sức chứa.");
        }
        if (countAssignedStudents(plan.getId()) == 0) {
            return ReadyGateResult.of("G11-vehicle", false,
                    "Chưa xếp học sinh nào lên xe.");
        }
        List<String> problems = new ArrayList<>();
        for (OperationVehicle vehicle : vehicles) {
            long studentCount = vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId());
            long adultCount = accompanyingRepository.countByOperationVehicleIdAndRosterStatus(
                    vehicle.getId(), AccompanyingRosterStatus.ACTIVE);
            long occupied = studentCount + adultCount;
            if (occupied == 0) {
                continue;
            }
            if (vehicle.getSeatCapacity() == null || vehicle.getSeatCapacity() < occupied) {
                problems.add("Xe \"" + vehicle.getVehicleType() + "\" (" + studentCount
                        + " học sinh + " + adultCount + " người đi kèm = " + occupied
                        + ") vượt sức chứa xe (" + vehicle.getSeatCapacity() + ").");
            }
        }
        boolean passed = problems.isEmpty();
        return ReadyGateResult.of("G11-vehicle", passed, passed ? null : String.join(" ", problems));
    }

    private ReadyGateResult checkPrepTasks(OperationPlan plan, List<String> warnings) {
        List<OperationPrepTaskItem> importantTasks = plan.getPrepTasks().stream()
                .filter(OperationPrepTaskItem::isImportant)
                .toList();
        if (importantTasks.isEmpty()) {
            return ReadyGateResult.of("G-PREP", false,
                    "Chưa có việc chuẩn bị quan trọng trên kế hoạch.");
        }
        List<OperationPrepTaskStatus> excluded = List.of(
                OperationPrepTaskStatus.DONE, OperationPrepTaskStatus.NOT_APPLICABLE);
        List<OperationPrepTaskItem> pendingImportant = importantTasks.stream()
                .filter(t -> !excluded.contains(t.getStatus()))
                .toList();
        boolean passed = pendingImportant.isEmpty();

        long pendingRegular = plan.getPrepTasks().stream()
                .filter(t -> !t.isImportant() && !excluded.contains(t.getStatus()))
                .count();
        if (pendingRegular > 0) {
            warnings.add(pendingRegular + " công việc chuẩn bị (không bắt buộc) vẫn chưa hoàn tất.");
        }
        return ReadyGateResult.of("G-PREP", passed,
                passed ? null : pendingImportant.size() + " công việc chuẩn bị QUAN TRỌNG chưa hoàn tất.");
    }

    private ReadyGateResult checkGuideAssignment(OperationPlan plan) {
        var coverage = guideAssignmentCoverageService.evaluate(plan);
        boolean passed = coverage.passed();
        return ReadyGateResult.of("G11-guide", passed,
                passed ? null : String.join(" ", coverage.problems()));
    }

    private ReadyGateResult checkTrackerAssignment(OperationPlan plan) {
        if (countActiveStudents(plan.getId()) == 0) {
            return ReadyGateResult.of("G11-tracker", false,
                    "Chưa có học sinh ACTIVE để kiểm tra thiết bị GPS.");
        }
        List<OperationVehicle> vehicles = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        List<OperationVehicle> loadedVehicles = vehicles.stream()
                .filter(v -> vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(v.getId()) > 0)
                .toList();
        if (loadedVehicles.isEmpty()) {
            return ReadyGateResult.of("G11-tracker", false,
                    "Chưa có xe nào được xếp học sinh để kiểm tra thiết bị GPS.");
        }
        List<String> problems = new ArrayList<>();
        for (OperationVehicle vehicle : loadedVehicles) {
            if (vehicle.getTrackerDeviceCode() == null || vehicle.getTrackerDeviceCode().isBlank()) {
                problems.add("Xe \"" + vehicle.getVehicleType() + "\" chưa được gán thiết bị GPS (tracker).");
            }
        }
        boolean passed = problems.isEmpty();
        return ReadyGateResult.of("G11-tracker", passed, passed ? null : String.join(" ", problems));
    }

    private ReadyGateResult checkCoordinates(OperationPlan plan) {
        if (!gateProperties.isCoordinateEnabled()) {
            return ReadyGateResult.of("G-COORD", true, null);
        }
        var checkpoints = checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        if (checkpoints.isEmpty()) {
            return ReadyGateResult.of("G-COORD", false, "Chưa có điểm dừng trên kế hoạch.");
        }
        long missing = checkpoints.stream()
                .filter(cp -> cp.getLatitude() == null || cp.getLongitude() == null)
                .count();
        boolean passed = missing == 0;
        return ReadyGateResult.of("G-COORD", passed,
                passed ? null : missing + " điểm dừng chưa có toạ độ.");
    }

    private ReadyGateResult checkInsurance(OperationPlan plan) {
        if (!gateProperties.isInsuranceEnabled()) {
            return ReadyGateResult.of("G16-insurance", true, null);
        }
        boolean passed = insuranceReadyGate.isSatisfied(plan.getId(), plan.getPlannedDate());
        return ReadyGateResult.of("G16-insurance", passed,
                passed ? null : "Chưa có file bảo hiểm được TM xác nhận (VERIFIED).");
    }

    private ReadyGateResult checkInsuranceUploaded(OperationPlan plan) {
        boolean uploaded = plan.getInsuranceDocuments().stream()
                .anyMatch(document -> document.getDocumentId() != null);
        return ReadyGateResult.of("G16-insurance", uploaded,
                uploaded ? null : "Chưa tải file bảo hiểm lên để Quản lý tour duyệt.");
    }

    private ReadyGateResult checkMealAllergy(OperationPlan plan) {
        if (!gateProperties.isMealAllergyEnabled()) {
            return ReadyGateResult.of("G17-meal", true, null);
        }
        if (countActiveStudents(plan.getId()) == 0) {
            return ReadyGateResult.of("G17-meal", false,
                    "Chưa có học sinh ACTIVE để kiểm tra dị ứng thực phẩm.");
        }
        boolean passed = mealAllergyReadyGate.isSatisfied(plan.getId());
        return ReadyGateResult.of("G17-meal", passed,
                passed ? null
                        : "Chưa xác nhận dị ứng thực phẩm tại checkpoint MEAL (hoặc còn HS CRITICAL dị ứng đồ ăn mà chưa có bữa để xác nhận).");
    }

    private ReadyGateResult checkExecutionItems(OperationPlan plan) {
        List<OperationPlanItem> items = planItemRepository
                .findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        if (items.isEmpty()) {
            return ReadyGateResult.of("G-EXECUTION-ITEMS", false,
                    "Chưa có hạng mục thực thi (điểm danh/livestream) trên kế hoạch.");
        }
        List<OperationVehicle> vehicles = vehicleRepository
                .findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        List<String> problems = new ArrayList<>();
        for (OperationPlanItem item : items) {
            if (item.getAnchorCheckpointId() == null || item.getPlannedStart() == null) {
                problems.add(item.getTitle() + " chưa có checkpoint/thời gian.");
                continue;
            }
            if ("ATTENDANCE".equals(item.getItemKind()) && item.isRequired()) {
                boolean hasRosteredVehicle = vehicles.stream()
                        .anyMatch(v -> vehicleRosterRepository
                                .countByOperationVehicleIdAndActiveTrue(v.getId()) > 0);
                if (!hasRosteredVehicle) {
                    problems.add(item.getTitle() + " chưa có xe được phân học sinh.");
                }
            }
            if ("LIVESTREAM".equals(item.getItemKind())) {
                OperationVehicle vehicle = item.getOperationVehicleId() == null ? null
                        : vehicles.stream()
                                .filter(v -> v.getId().equals(item.getOperationVehicleId()))
                                .findFirst()
                                .orElse(null);
                validateLivestreamAudience(item, vehicles, problems);
                if (vehicle == null || vehicle.getTourGuideProfileId() == null) {
                    problems.add(item.getTitle() + " chưa có xe/HDV phụ trách.");
                }
            }
        }
        boolean passed = problems.isEmpty();
        return ReadyGateResult.of("G-EXECUTION-ITEMS", passed,
                passed ? null : String.join(" ", problems));
    }

    private void validateLivestreamAudience(
            OperationPlanItem item,
            List<OperationVehicle> vehicles,
            List<String> problems) {
        try {
            JsonNode config = OBJECT_MAPPER.readTree(item.getLivestreamConfig());
            String scope = config.path("audienceScope").asText("VEHICLE");
            if (!LIVESTREAM_AUDIENCE_SCOPES.contains(scope)) {
                problems.add(item.getTitle() + " có phạm vi đối tượng livestream không hợp lệ.");
                return;
            }
            if (!"SELECTED_VEHICLES".equals(scope)) {
                return;
            }
            JsonNode audienceIds = config.path("audienceVehicleIds");
            if (!audienceIds.isArray() || audienceIds.isEmpty()) {
                problems.add(item.getTitle() + " chưa chọn xe đối tượng livestream.");
                return;
            }
            Set<UUID> planVehicleIds = new HashSet<>();
            vehicles.forEach(vehicle -> planVehicleIds.add(vehicle.getId()));
            for (JsonNode audienceId : audienceIds) {
                if (!planVehicleIds.contains(UUID.fromString(audienceId.asText()))) {
                    problems.add(item.getTitle() + " có xe đối tượng livestream không thuộc kế hoạch này.");
                    return;
                }
            }
        } catch (Exception exception) {
            problems.add(item.getTitle() + " có cấu hình đối tượng livestream không hợp lệ.");
        }
    }
}
