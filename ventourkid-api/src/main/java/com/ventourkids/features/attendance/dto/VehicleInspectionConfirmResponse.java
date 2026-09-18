package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record VehicleInspectionConfirmResponse(
        boolean confirmed,
        Instant confirmedAt,
        UUID confirmedBy,
        UUID planItemId,
        UUID operationVehicleId,
        Map<String, Boolean> checks
) {
}
