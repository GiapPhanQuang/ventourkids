package com.ventourkids.management.operationplan.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.dto.ReadyGateResult;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskItem;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanItemRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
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
 */
@Component
public class OperationPlanReadyValidator {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Set<String> LIVESTREAM_AUDIENCE_SCOPES =
            Set.of("VEHICLE", "ALL_TOUR", "SELECTED_VEHICLES");

    private final OperationCheckpointRepository checkpointRepository;
    private final OperationVehicleRepository vehicleRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final OperationPlanItemRepository planItemRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final OperationReadyGateProperties gateProperties;
    private final InsuranceReadyGate insuranceReadyGate;
    private final MealAllergyReadyGate mealAllergyReadyGate;

    public OperationPlanReadyValidator(OperationCheckpointRepository checkpointRepository,
            OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            OperationPlanItemRepository planItemRepository,
            BookingRosterAccompanyingRepository accompanyingRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            OperationReadyGateProperties gateProperties,
            InsuranceReadyGate insuranceReadyGate,
            MealAllergyReadyGate mealAllergyReadyGate) {
        this.checkpointRepository = checkpointRepository;
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.planItemRepository = planItemRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.gateProperties = gateProperties;
        this.insuranceReadyGate = insuranceReadyGate;
        this.mealAllergyReadyGate = mealAllergyReadyGate;
    }

    public ReadyCheckResponse check(OperationPlan plan) {
        List<ReadyGateResult> gates = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        gates.add(checkRoster(plan));
        gates.add(checkVehicleAssignment(plan));
        gates.add(checkVehicleCapacity(plan));
        gates.add(checkPrepTasks(plan, warnings));
        gates.add(checkGuideAssignment(plan));
        gates.add(checkCoordinates(plan));
        gates.add(checkInsurance(plan));
        gates.add(checkMealAllergy(plan));
        gates.add(checkExecutionItems(plan));

        boolean ready = gates.stream().allMatch(ReadyGateResult::passed);
        return new ReadyCheckResponse(ready, gates, warnings);
    }

    // G11-roster — BR-55: sĩ số đã xác nhận + danh sách đã chốt (khoá import).
    private ReadyGateResult checkRoster(OperationPlan plan) {
        boolean confirmed = plan.getSchoolRosterConfirmedAt() != null;
        boolean locked = plan.getRosterLockedAt() != null;
        if (confirmed && locked) {
            return new ReadyGateResult("G11-roster", true, null);
        }
        if (!confirmed && !locked) {
            return new ReadyGateResult("G11-roster", false,
                    "Chưa xác nhận sĩ số (BR-55) và chưa chốt danh sách (roster_locked_at).");
        }
        if (!confirmed) {
            return new ReadyGateResult("G11-roster", false,
                    "Sĩ số chưa được trường xác nhận (hoặc Ops xác nhận hộ qua ĐT).");
        }
        return new ReadyGateResult("G11-roster", false,
                "Danh sách học sinh chưa được chốt (roster_locked_at trống).");
    }

    // G11-group — F2: mọi em ACTIVE phải có 1 dòng operation_vehicle_rosters active (xếp vào 1 xe).
    private ReadyGateResult checkVehicleAssignment(OperationPlan plan) {
        long unassigned = vehicleRosterRepository.countUnassignedActiveStudents(plan.getId());
        boolean passed = unassigned == 0;
        return new ReadyGateResult("G11-group", passed,
                passed ? null : unassigned + " học sinh chưa được xếp vào xe nào.");
    }

    // G11-vehicle — BR-32: seat_capacity >= sĩ số trên xe (học sinh + người lớn đi kèm đã xếp).
    private ReadyGateResult checkVehicleCapacity(OperationPlan plan) {
        List<OperationVehicle> vehicles = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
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
        return new ReadyGateResult("G11-vehicle", passed, passed ? null : String.join(" ", problems));
    }

    // G-PREP — task important=true phải DONE; task thường chưa DONE chỉ cảnh báo (EDS-002 §6).
    private ReadyGateResult checkPrepTasks(OperationPlan plan, List<String> warnings) {
        List<OperationPrepTaskStatus> excluded = List.of(
                OperationPrepTaskStatus.DONE, OperationPrepTaskStatus.NOT_APPLICABLE);
        List<OperationPrepTaskItem> pendingImportant = plan.getPrepTasks().stream()
                .filter(OperationPrepTaskItem::isImportant)
                .filter(t -> !excluded.contains(t.getStatus()))
                .toList();
        boolean passed = pendingImportant.isEmpty();

        long pendingRegular = plan.getPrepTasks().stream()
                .filter(t -> !t.isImportant() && !excluded.contains(t.getStatus()))
                .count();
        if (pendingRegular > 0) {
            warnings.add(pendingRegular + " công việc chuẩn bị (không bắt buộc) vẫn chưa hoàn tất.");
        }
        return new ReadyGateResult("G-PREP", passed,
                passed ? null : pendingImportant.size() + " công việc chuẩn bị QUAN TRỌNG chưa hoàn tất.");
    }

    // G11-guide — BR-33: mỗi xe có chở học sinh phải có HDV, HDV đó còn ACTIVE trong registry
    // (không check trùng lịch — backlog). Xe chưa xếp học sinh nào (dư/dự phòng) không bắt buộc.
    private ReadyGateResult checkGuideAssignment(OperationPlan plan) {
        List<OperationVehicle> vehicles = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        List<String> problems = new ArrayList<>();
        for (OperationVehicle vehicle : vehicles) {
            long studentCount = vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId());
            if (studentCount == 0) {
                continue;
            }
            if (vehicle.getTourGuideProfileId() == null) {
                problems.add("Xe \"" + vehicle.getVehicleType() + "\" chưa được gán hướng dẫn viên.");
                continue;
            }
            TourGuideProfile guide = tourGuideProfileRepository.findById(vehicle.getTourGuideProfileId())
                    .orElse(null);
            if (guide == null || guide.getStatus() != TourGuideStatus.ACTIVE) {
                problems.add("Hướng dẫn viên của xe \"" + vehicle.getVehicleType() + "\" không còn hoạt động.");
            }
        }
        boolean passed = problems.isEmpty();
        return new ReadyGateResult("G11-guide", passed, passed ? null : String.join(" ", problems));
    }

    // G-COORD — every checkpoint must have lat/lng when coordinateEnabled (default on).
    private ReadyGateResult checkCoordinates(OperationPlan plan) {
        if (!gateProperties.isCoordinateEnabled()) {
            return new ReadyGateResult("G-COORD", true, null);
        }
        long missing = checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId()).stream()
                .filter(cp -> cp.getLatitude() == null || cp.getLongitude() == null)
                .count();
        boolean passed = missing == 0;
        return new ReadyGateResult("G-COORD", passed,
                passed ? null : missing + " điểm dừng chưa có toạ độ.");
    }

    // G16 — insurance file upload MVP (flagged; yml enables in runtime).
    private ReadyGateResult checkInsurance(OperationPlan plan) {
        if (!gateProperties.isInsuranceEnabled()) {
            return new ReadyGateResult("G16-insurance", true, null);
        }
        boolean passed = insuranceReadyGate.isSatisfied(plan.getId(), plan.getPlannedDate());
        return new ReadyGateResult("G16-insurance", passed,
                passed ? null : "Chưa có file bảo hiểm được TM xác nhận (VERIFIED).");
    }

    // G17 — meal allergy confirmation on MEAL checkpoints (flagged).
    private ReadyGateResult checkMealAllergy(OperationPlan plan) {
        if (!gateProperties.isMealAllergyEnabled()) {
            return new ReadyGateResult("G17-meal", true, null);
        }
        boolean passed = mealAllergyReadyGate.isSatisfied(plan.getId());
        return new ReadyGateResult("G17-meal", passed,
                passed ? null
                        : "Chưa xác nhận dị ứng thực phẩm tại checkpoint MEAL (hoặc còn HS CRITICAL dị ứng đồ ăn mà chưa có bữa để xác nhận).");
    }

    private ReadyGateResult checkExecutionItems(OperationPlan plan) {
        List<OperationPlanItem> items = planItemRepository
                .findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        List<OperationVehicle> vehicles = vehicleRepository
                .findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        List<String> problems = new ArrayList<>();
        for (OperationPlanItem item : items) {
            if (item.getAnchorCheckpointId() == null || item.getPlannedStart() == null) {
                problems.add(item.getTitle() + " chÆ°a cĂ³ checkpoint/thá»i gian.");
                continue;
            }
            if ("ATTENDANCE".equals(item.getItemKind()) && item.isRequired()) {
                boolean hasRosteredVehicle = vehicles.stream()
                        .anyMatch(v -> vehicleRosterRepository
                                .countByOperationVehicleIdAndActiveTrue(v.getId()) > 0);
                if (!hasRosteredVehicle) {
                    problems.add(item.getTitle() + " chÆ°a cĂ³ xe Ä‘Æ°á»£c phĂ¢n há»c sinh.");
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
                    problems.add(item.getTitle() + " chÆ°a cĂ³ xe/HDV phá»¥ trĂ¡ch.");
                }
            }
        }
        boolean passed = problems.isEmpty();
        return new ReadyGateResult("G-EXECUTION-ITEMS", passed,
                passed ? null : String.join(" ", problems));
    }

    private void validateLivestreamAudience(
            OperationPlanItem item,
            List<OperationVehicle> vehicles,
            List<String> problems) {
        try {
            JsonNode config = OBJECT_MAPPER.readTree(item.getConfig());
            String scope = config.path("audienceScope").asText("VEHICLE");
            if (!LIVESTREAM_AUDIENCE_SCOPES.contains(scope)) {
                problems.add(item.getTitle() + " has an invalid audienceScope.");
                return;
            }
            if (!"SELECTED_VEHICLES".equals(scope)) {
                return;
            }
            JsonNode audienceIds = config.path("audienceVehicleIds");
            if (!audienceIds.isArray() || audienceIds.isEmpty()) {
                problems.add(item.getTitle() + " has no selected audience vehicles.");
                return;
            }
            Set<UUID> planVehicleIds = new HashSet<>();
            vehicles.forEach(vehicle -> planVehicleIds.add(vehicle.getId()));
            for (JsonNode audienceId : audienceIds) {
                if (!planVehicleIds.contains(UUID.fromString(audienceId.asText()))) {
                    problems.add(item.getTitle() + " has an audience vehicle outside this plan.");
                    return;
                }
            }
        } catch (Exception exception) {
            problems.add(item.getTitle() + " has an invalid audience configuration.");
        }
    }
}
