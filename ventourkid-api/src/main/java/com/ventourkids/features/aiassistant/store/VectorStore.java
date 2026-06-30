package com.ventourkids.features.aiassistant.store;

import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.ScoredChunk;

import java.util.List;

/**
 * Local vector store for knowledge base embeddings.
 */
public interface VectorStore {
    void upsertAll(List<IndexedChunk> chunks);

    List<ScoredChunk> search(float[] queryEmbedding, int topK, double minScore);

    int size();

    boolean isReady();
}
