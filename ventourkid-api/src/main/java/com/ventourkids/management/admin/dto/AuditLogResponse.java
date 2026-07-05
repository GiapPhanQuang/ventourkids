package com.ventourkids.management.admin.dto;

import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(
        UUID id,
        UUID actorAccountId,
        String actorName,
        UUID targetAccountId,
        String targetName,
        String action,
        String reason,
        Instant createdAt
) {
}
