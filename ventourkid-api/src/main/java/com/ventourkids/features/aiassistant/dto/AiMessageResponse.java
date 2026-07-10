package com.ventourkids.features.aiassistant.dto;

import java.time.Instant;
import java.util.UUID;

public record AiMessageResponse(
        UUID id,
        String role,
        String content,
        String responseType,
        Boolean grounded,
        Instant createdAt
) {
}
