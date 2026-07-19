package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.OperationVehicle;

import java.util.UUID;

public record OperationVehicleDto(
        UUID id,
        UUID operationPlanId,
        String vehicleCode,
        String plateNumber,
        String vehicleType,
        Integer capacity,
        String status,
        long rosterCount) {
    public static OperationVehicleDto from(OperationVehicle value, long rosterCount) {
        return new OperationVehicleDto(value.getId(), value.getOperationPlanId(), value.getVehicleCode(),
                value.getPlateNumber(), value.getVehicleType(), value.getCapacity(), value.getStatus(), rosterCount);
    }
}
