package com.ventourkids.features.attendance.dto;

import java.util.List;
import java.util.UUID;

public record OfflineSyncResponse(
        int synced,
        int conflicts,
        List<RecordResult> records
) {
    public record RecordResult(
            UUID attendanceSessionId,
            UUID rosterStudentId,
            String result
    ) {
    }
}
