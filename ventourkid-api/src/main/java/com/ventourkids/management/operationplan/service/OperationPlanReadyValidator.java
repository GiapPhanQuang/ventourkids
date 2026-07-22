package com.ventourkids.management.operationplan.service;

import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.dto.ReadyCheckResponse;
import com.ventourkids.management.operationplan.dto.ReadyGateResult;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskItem;
import com.ventourkids.management.operationplan.entity.OperationPrepTaskStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * READY validator (EDS-002 §6). Every hard gate must pass for {@code ready=true}; a task that is
 * merely "not important" left un-DONE only produces a warning (not in {@code gates}, doesn't block).
 * G16/G17/G-COORD are skipped entirely (treated as passed) while their
 * {@link OperationReadyGateProperties} flag is off — see EDS-000 §9.3 "degrade graceful".
 */
@Component
public class OperationPlanReadyValidator {

    private final OperationCheckpointRepository checkpointRepository;
    private final OperationVehicleRepository vehicleRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final BookingRosterStudentRepository rosterStudentRepository;
    private final TourGuideProfileRepository tourGuideProfileRepository;
    private final OperationReadyGateProperties gateProperties;
    private final InsuranceReadyGate insuranceReadyGate;
    private final MealAllergyReadyGate mealAllergyReadyGate;

    public OperationPlanReadyValidator(OperationCheckpointRepository checkpointRepository,
            OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            BookingRosterStudentRepository rosterStudentRepository,
            TourGuideProfileRepository tourGuideProfileRepository,
            OperationReadyGateProperties gateProperties,
            InsuranceReadyGate insuranceReadyGate,
            MealAllergyReadyGate mealAllergyReadyGate) {
        this.checkpointRepository = checkpointRepository;
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.rosterStudentRepository = rosterStudentRepository;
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

        boolean ready = gates.stream().allMatch(ReadyGateResult::passed);
        return new ReadyCheckResponse(ready, gates, warnings);
    }

    // G11-roster — BR-55: danh sách phải chốt trước khi ready.
    private ReadyGateResult checkRoster(OperationPlan plan) {
        boolean passed = plan.getRosterLockedAt() != null;
        return new ReadyGateResult("G11-roster", passed,
                passed ? null : "Danh sách học sinh chưa được chốt (roster_locked_at trống).");
    }

    // G11-group — F2: mọi em ACTIVE phải có 1 dòng operation_vehicle_rosters active (xếp vào 1 xe).
    private ReadyGateResult checkVehicleAssignment(OperationPlan plan) {
        Set<UUID> activeStudentIds = rosterStudentRepository
                .findByOperationPlan_IdAndRosterStatus(plan.getId(), RosterStatus.ACTIVE).stream()
                .map(BookingRosterStudent::getId)
                .collect(Collectors.toSet());
        Set<UUID> assignedStudentIds = vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(plan.getId())
                .stream()
                .map(OperationVehicleRoster::getRosterStudentId)
                .collect(Collectors.toSet());
        long unassigned = activeStudentIds.stream().filter(id -> !assignedStudentIds.contains(id)).count();
        boolean passed = unassigned == 0;
        return new ReadyGateResult("G11-group", passed,
                passed ? null : unassigned + " học sinh chưa được xếp vào xe nào.");
    }

    // G11-vehicle — BR-32: seat_capacity >= sĩ số xe. accompanying_adults_count CHƯA có ở booking
    // (gap ghi nhận — xem memory project_resource_mgmt_docs), tạm tính thuần số học sinh trên xe.
    private ReadyGateResult checkVehicleCapacity(OperationPlan plan) {
        List<OperationVehicle> vehicles = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        List<String> problems = new ArrayList<>();
        for (OperationVehicle vehicle : vehicles) {
            long studentCount = vehicleRosterRepository.countByOperationVehicleIdAndActiveTrue(vehicle.getId());
            if (studentCount == 0) {
                continue;
            }
            if (vehicle.getSeatCapacity() == null || vehicle.getSeatCapacity() < studentCount) {
                problems.add("Xe \"" + vehicle.getVehicleType() + "\" (" + studentCount
                        + " học sinh) vượt sức chứa xe (" + vehicle.getSeatCapacity() + ").");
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

    // G-COORD — feature-flag off mặc định (EDS-000 §9.3: chờ Map4D wiring đầy đủ).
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

    // G16 — feature-flag off mặc định (chưa có feature bảo hiểm).
    private ReadyGateResult checkInsurance(OperationPlan plan) {
        if (!gateProperties.isInsuranceEnabled()) {
            return new ReadyGateResult("G16-insurance", true, null);
        }
        boolean passed = insuranceReadyGate.isSatisfied(plan.getId(), plan.getPlannedDate());
        return new ReadyGateResult("G16-insurance", passed,
                passed ? null : "Chưa có bảo hiểm VERIFIED phủ đủ ngày đi và sĩ số.");
    }

    // G17 — feature-flag off mặc định (chưa có feature checklist bữa ăn/y tế).
    private ReadyGateResult checkMealAllergy(OperationPlan plan) {
        if (!gateProperties.isMealAllergyEnabled()) {
            return new ReadyGateResult("G17-meal", true, null);
        }
        boolean passed = mealAllergyReadyGate.isSatisfied(plan.getId());
        return new ReadyGateResult("G17-meal", passed,
                passed ? null : "Chưa xác nhận dị ứng thực phẩm cho học sinh CRITICAL ở checkpoint bữa ăn.");
    }
}
