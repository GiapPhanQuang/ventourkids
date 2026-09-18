package com.ventourkids.features.attendance.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record VehicleInspectionOtpRequest(
        @NotNull UUID planItemId,
        UUID operationVehicleId
) {
}
