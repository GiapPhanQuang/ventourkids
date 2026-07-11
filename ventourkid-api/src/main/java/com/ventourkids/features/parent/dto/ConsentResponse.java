package com.ventourkids.features.parent.dto;

import java.time.Instant;
import java.util.UUID;

public record ConsentResponse(
        UUID studentId,
        String consentType,
        String status,
        Instant revokedAt
) {
}
