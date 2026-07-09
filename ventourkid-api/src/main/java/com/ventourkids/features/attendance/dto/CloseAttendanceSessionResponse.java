package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record CloseAttendanceSessionResponse(
        UUID sessionId,
        String status,
        Instant closedAt,
        Map<String, Integer> summary
) {
}
