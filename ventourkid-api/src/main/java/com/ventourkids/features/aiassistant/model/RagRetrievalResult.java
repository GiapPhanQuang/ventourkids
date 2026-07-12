package com.ventourkids.features.aiassistant.model;

import java.util.List;

public record RagRetrievalResult(List<ScoredChunk> chunks, double topScore) {
    public boolean hasChunks() {
        return chunks != null && !chunks.isEmpty();
    }
}
