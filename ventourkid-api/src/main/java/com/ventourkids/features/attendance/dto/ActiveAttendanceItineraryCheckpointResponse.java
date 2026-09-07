package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.UUID;

public record ActiveAttendanceItineraryCheckpointResponse(
        UUID id,
        int sortOrder,
        String kind,
        UUID activityId,
        String name,
        Instant plannedStart,
        String activityName,
        String destinationName,
        UUID destinationId,
        String progressStatus,
        Instant arrivedAt,
        Instant completedAt,
        boolean activityDone) {
}
