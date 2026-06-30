package com.ventourkids.features.aiassistant.model;

/**
 * A retrieved knowledge chunk with its similarity score.
 */
public record ScoredChunk(
        KnowledgeChunk chunk,
        double score
) {
}
