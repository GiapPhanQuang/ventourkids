package com.ventourkids.features.attendance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OfflineSyncRequest(
        @NotEmpty List<@Valid RecordItem> records
) {
    public record RecordItem(
            @NotNull UUID attendanceSessionId,
            @NotNull UUID planItemId,
            @NotNull UUID rosterStudentId,
            @NotNull String finalStatus,
            Instant recordedAt,
            String reason
    ) {
    }
}
