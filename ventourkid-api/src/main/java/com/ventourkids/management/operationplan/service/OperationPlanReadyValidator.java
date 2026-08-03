package com.ventourkids.management.operationplan.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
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
            Set.of("VEHICLE", "TOUR", "ALL_TOUR", "SELECTED_VEHICLES");

    private final OperationCheckpointRepository checkpointRepository;
    private final OperationVehicleRepository vehicleRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final OperationPlanItemRepository planItemRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final OperationReadyGateProperties gateProperties;
    private final InsuranceReadyGate insuranceReadyGate;
    private final MealAllergyReadyGate mealAllergyReadyGate;

    public OperationPlanReadyValidator(OperationCheckpointRepository checkpointRepository,
            OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            OperationPlanItemRepository planItemRepository,
            BookingRosterAccompanyingRepository accompanyingRepository,
            BookingRosterStudentRepository bookingRosterStudentRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            OperationReadyGateProperties gateProperties,
            InsuranceReadyGate insuranceReadyGate,
            MealAllergyReadyGate mealAllergyReadyGate) {
        this.checkpointRepository = checkpointRepository;
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.planItemRepository = planItemRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
        this.tourGuideProfileRepository = tourGuideProfileRepository;
        this.gateProperties = gateProperties;
        this.insuranceReadyGate = insuranceReadyGate;
        this.mealAllergyReadyGate = mealAllergyReadyGate;
    }

    private long countActiveStudents(UUID planId) {
        return bookingRosterStudentRepository.countByOperationPlan_IdAndRosterStatus(
                planId, RosterStatus.ACTIVE);
    }

    private long countAssignedStudents(UUID planId) {
        return vehicleRosterRepository.countByOperationPlanIdAndActiveTrue(planId);
    }

    public ReadyCheckResponse check(OperationPlan plan) {
        List<ReadyGateResult> gates = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        gates.add(checkRoster(plan));
        gates.add(checkVehicleAssignment(plan));
        gates.add(checkVehicleCapacity(plan));
        gates.add(checkPrepTasks(plan, warnings));
        gates.add(checkGuideAssignment(plan));
        gates.add(checkTrackerAssignment(plan));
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

    // G11-group — F2: phải có HS ACTIVE và mọi em đều đã xếp xe (không đạt khi roster trống).
    private ReadyGateResult checkVehicleAssignment(OperationPlan plan) {
        long activeStudents = countActiveStudents(plan.getId());
        if (activeStudents == 0) {
            return new ReadyGateResult("G11-group", false,
                    "Chưa có học sinh ACTIVE trên danh sách.");
        }
        long unassigned = vehicleRosterRepository.countUnassignedActiveStudents(plan.getId());
        boolean passed = unassigned == 0;
        return new ReadyGateResult("G11-group", passed,
                passed ? null : unassigned + " học sinh chưa được xếp vào xe nào.");
    }

    // G11-vehicle — BR-32: phải có xe + đã xếp HS; seat_capacity >= sĩ số trên từng xe.
    private ReadyGateResult checkVehicleCapacity(OperationPlan plan) {
        List<OperationVehicle> vehicles = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        if (vehicles.isEmpty()) {
            return new ReadyGateResult("G11-vehicle", false, "Chưa có xe trên kế hoạch vận hành.");
        }
        if (countActiveStudents(plan.getId()) == 0) {
            return new ReadyGateResult("G11-vehicle", false,
                    "Chưa có học sinh ACTIVE để kiểm tra sức chứa.");
        }
        if (countAssignedStudents(plan.getId()) == 0) {
            return new ReadyGateResult("G11-vehicle", false,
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
        return new ReadyGateResult("G11-vehicle", passed, passed ? null : String.join(" ", problems));
    }

    // G-PREP — phải có ít nhất 1 task important; important chưa DONE thì fail (EDS-002 §6).
    private ReadyGateResult checkPrepTasks(OperationPlan plan, List<String> warnings) {
        List<OperationPrepTaskItem> importantTasks = plan.getPrepTasks().stream()
                .filter(OperationPrepTaskItem::isImportant)
                .toList();
        if (importantTasks.isEmpty()) {
            return new ReadyGateResult("G-PREP", false,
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
        return new ReadyGateResult("G-PREP", passed,
                passed ? null : pendingImportant.size() + " công việc chuẩn bị QUAN TRỌNG chưa hoàn tất.");
    }

    // G11-guide — phải có xe đang chở HS và mỗi xe đó có HDV ACTIVE.
    private ReadyGateResult checkGuideAssignment(OperationPlan plan) {
        if (countActiveStudents(plan.getId()) == 0) {
            return new ReadyGateResult("G11-guide", false,
                    "Chưa có học sinh ACTIVE để kiểm tra hướng dẫn viên.");
        }
        List<OperationVehicle> vehicles = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        List<OperationVehicle> loadedVehicles = vehicles.stream()
                .filter(v -> vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(v.getId()) > 0)
                .toList();
        if (loadedVehicles.isEmpty()) {
            return new ReadyGateResult("G11-guide", false,
                    "Chưa có xe nào được xếp học sinh để kiểm tra hướng dẫn viên.");
        }
        List<String> problems = new ArrayList<>();
        for (OperationVehicle vehicle : loadedVehicles) {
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

    // G11-tracker — mỗi xe đang chở HS phải có tracker_device_code (reservation trước READY).
    private ReadyGateResult checkTrackerAssignment(OperationPlan plan) {
        if (countActiveStudents(plan.getId()) == 0) {
            return new ReadyGateResult("G11-tracker", false,
                    "Chưa có học sinh ACTIVE để kiểm tra thiết bị GPS.");
        }
        List<OperationVehicle> vehicles = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        List<OperationVehicle> loadedVehicles = vehicles.stream()
                .filter(v -> vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(v.getId()) > 0)
                .toList();
        if (loadedVehicles.isEmpty()) {
            return new ReadyGateResult("G11-tracker", false,
                    "Chưa có xe nào được xếp học sinh để kiểm tra thiết bị GPS.");
        }
        List<String> problems = new ArrayList<>();
        for (OperationVehicle vehicle : loadedVehicles) {
            if (vehicle.getTrackerDeviceCode() == null || vehicle.getTrackerDeviceCode().isBlank()) {
                problems.add("Xe \"" + vehicle.getVehicleType() + "\" chưa được gán thiết bị GPS (tracker).");
            }
        }
        boolean passed = problems.isEmpty();
        return new ReadyGateResult("G11-tracker", passed, passed ? null : String.join(" ", problems));
    }

    // G-COORD — phải có checkpoint; mọi checkpoint phải có lat/lng khi coordinateEnabled.
    private ReadyGateResult checkCoordinates(OperationPlan plan) {
        if (!gateProperties.isCoordinateEnabled()) {
            return new ReadyGateResult("G-COORD", true, null);
        }
        var checkpoints = checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        if (checkpoints.isEmpty()) {
            return new ReadyGateResult("G-COORD", false, "Chưa có điểm dừng trên kế hoạch.");
        }
        long missing = checkpoints.stream()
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
        if (countActiveStudents(plan.getId()) == 0) {
            return new ReadyGateResult("G17-meal", false,
                    "Chưa có học sinh ACTIVE để kiểm tra dị ứng thực phẩm.");
        }
        boolean passed = mealAllergyReadyGate.isSatisfied(plan.getId());
        return new ReadyGateResult("G17-meal", passed,
                passed ? null
                        : "Chưa xác nhận dị ứng thực phẩm tại checkpoint MEAL (hoặc còn HS CRITICAL dị ứng đồ ăn mà chưa có bữa để xác nhận).");
    }

    private ReadyGateResult checkExecutionItems(OperationPlan plan) {
        List<OperationPlanItem> items = planItemRepository
                .findByOperationPlanIdOrderBySortOrderAsc(plan.getId());
        if (items.isEmpty()) {
            return new ReadyGateResult("G-EXECUTION-ITEMS", false,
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
        return new ReadyGateResult("G-EXECUTION-ITEMS", passed,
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
