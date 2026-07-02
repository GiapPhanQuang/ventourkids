package com.ventourkids.features.aiassistant.store;

import java.util.List;

/**
 * Persisted embedding snapshot for the approved knowledge base.
 */
public record VectorSnapshot(
        int version,
        String contentHash,
        String embeddingModel,
        List<VectorSnapshotEntry> entries
) {
    public record VectorSnapshotEntry(
            String chunkId,
            String section,
            List<String> audience,
            String question,
            String answer,
            String content,
            boolean placeholder,
            List<Double> embedding
    ) {
    }
}
