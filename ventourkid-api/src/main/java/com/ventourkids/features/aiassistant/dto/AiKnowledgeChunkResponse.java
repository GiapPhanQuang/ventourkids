package com.ventourkids.features.aiassistant.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AiKnowledgeChunkResponse(
        UUID id,
        String chunkKey,
        String section,
        List<String> audience,
        String question,
        String answer,
        boolean enabled,
        boolean placeholder,
        int sortOrder,
        String sourceType,
        String sourceRef,
        UUID documentMetadataId,
        Instant updatedAt
) {
}
