package com.ventourkids.features.identity.dto;

import com.ventourkids.features.identity.entity.AnonymizationRequestStatus;

import java.time.Instant;
import java.util.UUID;

public record AnonymizationRequestResponse(
        UUID requestId,
        UUID requesterAccountId,
        UUID targetAccountId,
        AnonymizationRequestStatus status,
        String reason,
        Instant createdAt,
        Instant resolvedAt
) {
}
