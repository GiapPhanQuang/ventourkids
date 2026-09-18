package com.ventourkids.features.attendance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record OfflineSyncRequest(
        List<@Valid RecordItem> records,
        List<@Valid CommandItem> commands
) {
    public OfflineSyncRequest(List<@Valid RecordItem> records) {
        this(records, null);
    }

    @AssertTrue(message = "records or commands must not be empty")
    public boolean hasSyncPayload() {
        return (records != null && !records.isEmpty()) || (commands != null && !commands.isEmpty());
    }

    public record RecordItem(
            @NotNull UUID attendanceSessionId,
            @NotNull UUID planItemId,
            @NotNull UUID rosterStudentId,
            @NotNull String finalStatus,
            Instant recordedAt,
            String reason,
            UUID clientMutationId,
            Long baseVersion,
            Instant serverUpdatedAt
    ) {
        public RecordItem(
                UUID attendanceSessionId,
                UUID planItemId,
                UUID rosterStudentId,
                String finalStatus,
                Instant recordedAt,
                String reason) {
            this(attendanceSessionId, planItemId, rosterStudentId, finalStatus, recordedAt, reason, null, null, null);
        }
    }

    public record CommandItem(
            @NotNull UUID clientMutationId,
            @NotBlank String type,
            Instant clientCreatedAt,
            Long baseVersion,
            Instant serverUpdatedAt,
            @NotNull Map<String, Object> payload
    ) {
    }
}
