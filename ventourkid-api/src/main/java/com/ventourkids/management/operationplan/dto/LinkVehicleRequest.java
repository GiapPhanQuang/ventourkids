package com.ventourkids.management.operationplan.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Gán xe thật từ registry (R2) vào dòng operation_vehicles — auto điền biển số/sức chứa từ registry. */
public class LinkVehicleRequest {
    @NotNull
    private UUID vehicleId;

    public UUID getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(UUID vehicleId) {
        this.vehicleId = vehicleId;
    }
}
