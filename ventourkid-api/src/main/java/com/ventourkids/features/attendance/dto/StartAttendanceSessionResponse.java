package com.ventourkids.features.attendance.dto;

import java.util.UUID;

public record StartAttendanceSessionResponse(
        UUID sessionId,
        UUID checkpointId,
        String status,
        int studentCount,
        String scheduleWarning
) {
}
