package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record OfflineSyncResponse(
        int synced,
        int conflicts,
        List<RecordResult> records,
        List<CommandResult> commands
) {
    public OfflineSyncResponse(int synced, int conflicts, List<RecordResult> records) {
        this(synced, conflicts, records, Collections.emptyList());
    }

    public record RecordResult(
            UUID attendanceSessionId,
            UUID rosterStudentId,
            String result,
            UUID clientMutationId,
            String type,
            String conflictCode,
            Long serverVersion,
            Instant serverUpdatedAt,
            Map<String, Object> serverValue
    ) {
        public RecordResult(UUID attendanceSessionId, UUID rosterStudentId, String result) {
            this(attendanceSessionId, rosterStudentId, result, null, null, null, null, null, null);
        }
    }

    public record CommandResult(
            UUID clientMutationId,
            String type,
            String result,
            String conflictCode,
            Long serverVersion,
            Instant serverUpdatedAt,
            Map<String, Object> serverValue
    ) {
        public static CommandResult synced(UUID clientMutationId, String type) {
            return new CommandResult(clientMutationId, type, "SYNCED", null, null, null, null);
        }

        public static CommandResult conflict(
                UUID clientMutationId,
                String type,
                String conflictCode,
                Long serverVersion,
                Instant serverUpdatedAt,
                Map<String, Object> serverValue) {
            return new CommandResult(
                    clientMutationId,
                    type,
                    "CONFLICT",
                    conflictCode,
                    serverVersion,
                    serverUpdatedAt,
                    serverValue);
        }
    }
}
