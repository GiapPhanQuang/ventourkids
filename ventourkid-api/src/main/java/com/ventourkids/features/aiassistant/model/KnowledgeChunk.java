package com.ventourkids.features.aiassistant.model;

import java.util.List;

/**
 * A semantic chunk parsed from the approved VentourKids knowledge base.
 */
public record KnowledgeChunk(
        String chunkId,
        String section,
        List<String> audience,
        String question,
        String answer,
        String content,
        boolean placeholder
) {
}
