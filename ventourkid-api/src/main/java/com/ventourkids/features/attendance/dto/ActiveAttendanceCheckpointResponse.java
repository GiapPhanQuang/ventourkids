package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.UUID;

public record ActiveAttendanceCheckpointResponse(
        UUID planItemId,
        UUID checkpointId,
        String name,
        int sortOrder,
        String kind,
        Instant plannedStart,
        Instant plannedEnd
) {
}
