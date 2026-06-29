package com.ventourkids.features.aiassistant.model;

/**
 * A knowledge chunk with its embedding vector for vector store indexing.
 */
public record IndexedChunk(
        KnowledgeChunk chunk,
        float[] embedding
) {
}
