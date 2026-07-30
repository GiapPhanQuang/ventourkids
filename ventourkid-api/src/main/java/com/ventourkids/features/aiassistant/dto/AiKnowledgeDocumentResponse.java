package com.ventourkids.features.aiassistant.dto;

import java.time.Instant;
import java.util.UUID;

public record AiKnowledgeDocumentResponse(
        UUID id,
        UUID documentMetadataId,
        String sourceRef,
        String originalFileName,
        String storagePath,
        boolean active,
        UUID uploadedBy,
        Instant updatedAt
) {
}
