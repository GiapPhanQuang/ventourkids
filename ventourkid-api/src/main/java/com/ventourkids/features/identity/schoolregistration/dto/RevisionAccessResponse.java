package com.ventourkids.features.identity.schoolregistration.dto;

import java.time.Instant;
import java.util.UUID;

public record RevisionAccessResponse(
        UUID sessionId,
        String revisionToken,
        Instant tokenExpiresAt
) {}
