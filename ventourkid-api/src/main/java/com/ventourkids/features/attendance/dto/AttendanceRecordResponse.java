package com.ventourkids.features.attendance.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AttendanceRecordResponse(
        UUID sessionId,
        UUID checkpointId,
        UUID rosterStudentId,
        String finalStatus,
        String method,
        BigDecimal confidence,
        String overrideReason,
        Instant recordedAt
) {
}
