package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.UUID;

public record ActiveAttendanceItineraryItemResponse(
        UUID planItemId,
        String itemKind,
        UUID checkpointId,
        String checkpointName,
        String checkpointKind,
        UUID operationVehicleId,
        String vehicleLabel,
        String title,
        boolean required,
        Instant plannedStart,
        Instant plannedEnd,
        int sortOrder,
        UUID activityId,
        String activityName,
        String destinationName,
        String executionStatus,
        boolean completed,
        /** From attendance_config.legType: BOARDING | ALIGHTING (null for non-attendance). */
        String legType) {
}
