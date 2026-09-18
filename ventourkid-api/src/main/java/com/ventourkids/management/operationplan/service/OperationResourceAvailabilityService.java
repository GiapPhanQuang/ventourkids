package com.ventourkids.management.operationplan.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Chặn trùng tài nguyên trên khung giờ đón–trả (PICKUP → DROPOFF).
 * HDV: theo {@code tour_guide_profile_id}. Xe: theo biển số đã chuẩn hóa (không còn catalog vehicles).
 * Hai kế hoạch sát nhau (giờ trả = giờ đón kế tiếp) được phép.
 */
@Service
public class OperationResourceAvailabilityService {
    private static final Set<OperationPlanStatus> RESERVING_STATUSES = EnumSet.of(
            OperationPlanStatus.APPROVED, OperationPlanStatus.READY, OperationPlanStatus.IN_PROGRESS);

    private final OperationPlanRepository planRepository;
    private final OperationVehicleRepository vehicleRepository;
    private final OperationCheckpointRepository checkpointRepository;

    public OperationResourceAvailabilityService(OperationPlanRepository planRepository,
            OperationVehicleRepository vehicleRepository,
            OperationCheckpointRepository checkpointRepository) {
        this.planRepository = planRepository;
        this.vehicleRepository = vehicleRepository;
        this.checkpointRepository = checkpointRepository;
    }

    public void validateGuide(UUID planId, UUID tourGuideProfileId) {
        Window candidate = requireWindow(planId);
        for (OperationVehicle other : vehicleRepository.findByTourGuideProfileId(tourGuideProfileId)) {
            rejectIfConflicting(planId, candidate, other, "tour guide",
                    tourGuideProfileId != null ? tourGuideProfileId.toString() : null);
        }
    }

    /**
     * Cùng biển số được dùng trên nhiều kế hoạch nếu khung giờ không chồng.
     * {@code excludeVehicleRowId} là dòng xe đang sửa (bỏ qua chính nó).
     */
    public void validatePlate(UUID planId, String plateNumber, UUID excludeVehicleRowId) {
        String normalized = normalizePlate(plateNumber);
        if (normalized == null) {
            return;
        }
        List<OperationVehicle> others = vehicleRepository.findByNormalizedPlateNumber(normalized);
        for (OperationVehicle other : others) {
            if (excludeVehicleRowId != null && excludeVehicleRowId.equals(other.getId())) {
                continue;
            }
            if (planId.equals(other.getOperationPlanId())) {
                throw new AppException("OPPLAN_PLATE_DUPLICATE_ON_PLAN",
                        "Biển số " + normalized + " đã được nhập trên một xe khác của cùng kế hoạch vận hành.",
                        HttpStatus.CONFLICT);
            }
        }
        Window candidate = tryWindow(planId);
        if (candidate == null) {
            return;
        }
        for (OperationVehicle other : others) {
            if (excludeVehicleRowId != null && excludeVehicleRowId.equals(other.getId())) {
                continue;
            }
            rejectIfConflicting(planId, candidate, other, "vehicle", normalized);
        }
    }

    /** Re-check when a draft begins reserving resources (APPROVED/READY). */
    public void validatePlanResources(OperationPlan plan) {
        List<OperationVehicle> vehicles = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        if (vehicles.stream().noneMatch(v -> v.getTourGuideProfileId() != null || hasPlate(v))) {
            return;
        }
        for (OperationVehicle vehicle : vehicles) {
            if (vehicle.getTourGuideProfileId() != null) {
                validateGuide(plan.getId(), vehicle.getTourGuideProfileId());
            }
            if (hasPlate(vehicle)) {
                validatePlate(plan.getId(), vehicle.getPlateNumber(), vehicle.getId());
            }
        }
    }

    static String normalizePlate(String plateNumber) {
        if (!StringUtils.hasText(plateNumber)) {
            return null;
        }
        String normalized = plateNumber.trim().toUpperCase(Locale.ROOT).replaceAll("[\\s.\\-]", "");
        return normalized.isEmpty() ? null : normalized;
    }

    private static boolean hasPlate(OperationVehicle vehicle) {
        return normalizePlate(vehicle.getPlateNumber()) != null;
    }

    private void rejectIfConflicting(UUID candidatePlanId, Window candidate, OperationVehicle other,
            String resourceType, String resourceLabel) {
        if (candidatePlanId.equals(other.getOperationPlanId())) {
            return;
        }
        OperationPlan otherPlan = planRepository.findById(other.getOperationPlanId()).orElse(null);
        if (otherPlan == null || !RESERVING_STATUSES.contains(otherPlan.getStatus())) {
            return;
        }
        Window otherWindow = requireWindow(otherPlan.getId());
        // End equal to the next plan's start is a valid hand-over, not an overlap.
        if (candidate.start().isBefore(otherWindow.end()) && otherWindow.start().isBefore(candidate.end())) {
            String label = resourceLabel == null || resourceLabel.isBlank() ? other.getId().toString() : resourceLabel;
            throw new AppException("OPPLAN_RESOURCE_TIME_CONFLICT",
                    "The " + resourceType + " " + label + " is already reserved by operation plan "
                            + otherPlan.getId() + " from " + otherWindow.start() + " to " + otherWindow.end(),
                    HttpStatus.CONFLICT);
        }
    }

    private Window tryWindow(UUID planId) {
        try {
            return requireWindow(planId);
        } catch (AppException ex) {
            if ("OPPLAN_RESOURCE_WINDOW_REQUIRED".equals(ex.getCode())) {
                return null;
            }
            throw ex;
        }
    }

    private Window requireWindow(UUID planId) {
        List<OperationCheckpoint> checkpoints = checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId);
        OperationCheckpoint pickup = checkpoints.stream()
                .filter(c -> "PICKUP".equalsIgnoreCase(c.getKind()))
                .findFirst().orElse(null);
        OperationCheckpoint dropoff = checkpoints.stream()
                .filter(c -> "DROPOFF".equalsIgnoreCase(c.getKind()))
                .reduce((first, second) -> second).orElse(null);
        if (pickup == null || dropoff == null || pickup.getPlannedStart() == null || dropoff.getPlannedStart() == null) {
            throw new AppException("OPPLAN_RESOURCE_WINDOW_REQUIRED",
                    "Vehicle/GPS assignment requires scheduled times for both PICKUP and DROPOFF checkpoints",
                    HttpStatus.CONFLICT);
        }
        Instant start = pickup.getPlannedStart();
        Instant end = dropoff.getPlannedStart();
        if (!end.isAfter(start)) {
            throw new AppException("OPPLAN_RESOURCE_WINDOW_INVALID",
                    "DROPOFF scheduled time must be after PICKUP scheduled time", HttpStatus.BAD_REQUEST);
        }
        return new Window(start, end);
    }

    private record Window(Instant start, Instant end) { }
}
