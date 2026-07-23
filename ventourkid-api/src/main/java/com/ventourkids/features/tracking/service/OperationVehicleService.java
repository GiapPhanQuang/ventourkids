package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.OpsDto.*;
import com.ventourkids.features.tracking.entity.OperationVehicle;
import com.ventourkids.features.tracking.entity.OperationVehicleRoster;
import com.ventourkids.features.tracking.repository.OperationVehicleRepository;
import com.ventourkids.features.tracking.repository.OperationVehicleRosterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OperationVehicleService {

    private final OperationVehicleRepository operationVehicleRepository;
    private final OperationVehicleRosterRepository operationVehicleRosterRepository;

    @Transactional
    public OperationVehicle createOperationVehicle(CreateVehicleRequest request) {
        OperationVehicle vehicle = OperationVehicle.builder()
                .operationPlanId(request.getOperationPlanId())
                .vehicleType(request.getVehicleType())
                .vehicleId(request.getVehicleId())
                .seatCapacity(request.getSeatCapacity())
                .plateNumber(request.getPlateNumber())
                .driverName(request.getDriverName())
                .driverPhone(request.getDriverPhone())
                .tourGuideProfileId(request.getTourGuideProfileId())
                .trackerDeviceCode(request.getTrackerDeviceCode())
                .build();
        return operationVehicleRepository.save(vehicle);
    }

    public List<OperationVehicle> getVehiclesByPlan(UUID operationPlanId) {
        return operationVehicleRepository.findByOperationPlanId(operationPlanId);
    }

    @Transactional
    public OperationVehicleRoster assignStudentToVehicle(AssignStudentToVehicleRequest request) {
        OperationVehicle vehicle = operationVehicleRepository.findById(request.getOperationVehicleId())
                .orElseThrow(() -> new IllegalArgumentException("Operation vehicle not found"));
        UUID planId = request.getOperationPlanId() != null
                ? request.getOperationPlanId()
                : vehicle.getOperationPlanId();
        if (planId == null) {
            throw new IllegalArgumentException("operationPlanId is required");
        }
        if (!planId.equals(vehicle.getOperationPlanId())) {
            throw new IllegalArgumentException("operationPlanId does not match vehicle plan");
        }

        // Unassign any existing active roster assignment for this student
        operationVehicleRosterRepository.findByRosterStudentIdAndUnassignedAtIsNull(request.getRosterStudentId())
                .forEach(r -> {
                    r.setActive(false);
                    r.setUnassignedAt(Instant.now());
                    operationVehicleRosterRepository.save(r);
                });

        OperationVehicleRoster roster = OperationVehicleRoster.builder()
                .operationPlanId(planId)
                .operationVehicleId(request.getOperationVehicleId())
                .rosterStudentId(request.getRosterStudentId())
                .assignedByAccountId(request.getAssignedByAccountId())
                .active(true)
                .assignedAt(Instant.now())
                .build();

        return operationVehicleRosterRepository.save(roster);
    }

    public List<OperationVehicleRoster> getVehicleRoster(UUID operationVehicleId) {
        return operationVehicleRosterRepository.findByOperationVehicleId(operationVehicleId);
    }
}
