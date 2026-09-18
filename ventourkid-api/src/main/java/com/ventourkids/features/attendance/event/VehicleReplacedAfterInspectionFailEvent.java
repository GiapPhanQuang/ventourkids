package com.ventourkids.features.attendance.event;

import java.util.UUID;

/** Fired when plate/driver are changed on a vehicle that previously failed inspection. */
public record VehicleReplacedAfterInspectionFailEvent(
        UUID operationPlanId,
        UUID operationVehicleId,
        UUID actorAccountId,
        String previousPlateNumber,
        String previousDriverName,
        String previousDriverPhone,
        String plateNumber,
        String driverName,
        String driverPhone
) {
}
