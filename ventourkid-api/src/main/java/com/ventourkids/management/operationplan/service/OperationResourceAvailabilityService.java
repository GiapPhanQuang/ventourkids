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

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Validates physical vehicle and GPS reservations against the plan's pickup-to-dropoff window. */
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

    public void validateVehicle(UUID planId, UUID vehicleId) {
        Window candidate = requireWindow(planId);
        for (OperationVehicle other : vehicleRepository.findByVehicleId(vehicleId)) {
            rejectIfConflicting(planId, candidate, other, "vehicle", other.getPlateNumber());
        }
    }

    public void validateTracker(UUID planId, String deviceCode) {
        Window candidate = requireWindow(planId);
        for (OperationVehicle other : vehicleRepository.findByTrackerDeviceCodeIgnoreCase(deviceCode)) {
            rejectIfConflicting(planId, candidate, other, "tracker", deviceCode);
        }
    }

    public void validateGuide(UUID planId, UUID tourGuideProfileId) {
        Window candidate = requireWindow(planId);
        for (OperationVehicle other : vehicleRepository.findByTourGuideProfileId(tourGuideProfileId)) {
            rejectIfConflicting(planId, candidate, other, "tour guide",
                    tourGuideProfileId != null ? tourGuideProfileId.toString() : null);
        }
    }

    /** Re-check when a draft begins reserving resources (APPROVED/READY). */
    public void validatePlanResources(OperationPlan plan) {
        List<OperationVehicle> vehicles = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId());
        if (vehicles.stream().noneMatch(v -> v.getVehicleId() != null
                || (v.getTrackerDeviceCode() != null && !v.getTrackerDeviceCode().isBlank())
                || v.getTourGuideProfileId() != null)) {
            return;
        }
        for (OperationVehicle vehicle : vehicles) {
            if (vehicle.getVehicleId() != null) {
                validateVehicle(plan.getId(), vehicle.getVehicleId());
            }
            if (vehicle.getTrackerDeviceCode() != null && !vehicle.getTrackerDeviceCode().isBlank()) {
                validateTracker(plan.getId(), vehicle.getTrackerDeviceCode());
            }
            if (vehicle.getTourGuideProfileId() != null) {
                validateGuide(plan.getId(), vehicle.getTourGuideProfileId());
            }
        }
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
