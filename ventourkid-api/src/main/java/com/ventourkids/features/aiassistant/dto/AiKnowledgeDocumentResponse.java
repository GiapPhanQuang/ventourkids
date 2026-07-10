package com.ventourkids.features.aiassistant.dto;

import java.time.Instant;
import java.util.UUID;

public record AiKnowledgeDocumentResponse(
        UUID id,
        String originalFileName,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
