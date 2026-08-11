package com.ventourkids.features.attendance.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record AttendanceSessionResultsResponse(
        UUID sessionId,
        String status,
        Map<String, Integer> summary,
        List<RecordItem> records
) {
    public record RecordItem(
            UUID rosterStudentId,
            UUID checkpointId,
            String studentName,
            String status,
            String method,
            BigDecimal confidence,
            String overrideReason
    ) {
    }
}
