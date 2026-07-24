package com.ventourkids.features.aiassistant.dto;

import java.time.Instant;
import java.util.UUID;

public record AiFaqEntryResponse(
        UUID id,
        String question,
        String answer,
        boolean enabled,
        int sortOrder,
        Instant updatedAt
) {
}
