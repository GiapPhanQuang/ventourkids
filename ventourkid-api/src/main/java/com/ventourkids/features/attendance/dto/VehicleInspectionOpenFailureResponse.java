package com.ventourkids.features.attendance.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Open (awaiting replacement) vehicle inspection failure for ops dashboard. */
public record VehicleInspectionOpenFailureResponse(
        UUID operationPlanId,
        UUID planItemId,
        UUID operationVehicleId,
        UUID bookingId,
        String schoolName,
        String tourLabel,
        LocalDate plannedDate,
        String failedPlate,
        String failedDriverName,
        String reason,
        String failedAt,
        boolean awaitingReplacement,
        List<String> failedCheckKeys
) {
}
