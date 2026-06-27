package com.ventourkids.features.schoolregistration.dto;

import java.time.Instant;
import java.util.UUID;

public record RevisionAccessResponse(
        UUID sessionId,
        String revisionToken,
        Instant tokenExpiresAt
) {}
