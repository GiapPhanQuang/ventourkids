package com.ventourkids.features.attendance.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AttendanceSessionClosedEvent(
        UUID sessionId,
        UUID actorAccountId,
        Map<String, Integer> summary,
        Instant closedAt) {
}
