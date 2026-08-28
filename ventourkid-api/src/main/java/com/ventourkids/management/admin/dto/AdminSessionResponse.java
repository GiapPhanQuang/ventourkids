package com.ventourkids.management.admin.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminSessionResponse(
        String sessionId,
        UUID accountId,
        String accountName,
        String email,
        String deviceId,
        String ipAddress,
        String userAgent,
        boolean active,
        Instant createdAt,
        Instant expiresAt,
        Instant revokedAt
) {
}
