package com.ventourkids.features.attendance.event;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record VehicleInspectionFailedEvent(
        UUID operationPlanId,
        UUID planItemId,
        UUID operationVehicleId,
        UUID failedByAccountId,
        String reason,
        Map<String, Boolean> checks,
        List<String> failedCheckKeys,
        String plateNumber,
        String driverName,
        int evidencePhotoCount
) {
}
