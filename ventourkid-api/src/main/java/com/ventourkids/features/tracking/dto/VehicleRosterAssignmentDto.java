package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.OperationVehicleRoster;

import java.time.Instant;
import java.util.UUID;

public record VehicleRosterAssignmentDto(
        UUID id,
        UUID operationPlanId,
        UUID operationVehicleId,
        UUID rosterStudentId,
        UUID assignedByAccountId,
        Instant assignedAt,
        boolean active) {
    public static VehicleRosterAssignmentDto from(OperationVehicleRoster value) {
        return new VehicleRosterAssignmentDto(value.getId(), value.getOperationPlanId(),
                value.getOperationVehicleId(), value.getRosterStudentId(), value.getAssignedByAccountId(),
                value.getAssignedAt(), value.isActive());
    }
}
