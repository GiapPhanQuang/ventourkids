package com.ventourkids.features.aiassistant.store;

import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import com.ventourkids.features.aiassistant.util.VectorMath;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * In-memory vector store with cosine similarity search.
 */
@Component
public class InMemoryVectorStore implements VectorStore {
    private final CopyOnWriteArrayList<IndexedChunk> entries = new CopyOnWriteArrayList<>();

    @Override
    public void upsertAll(List<IndexedChunk> chunks) {
        entries.clear();
        if (chunks != null) {
            entries.addAll(chunks);
        }
    }

    /**
     * Replace existing entries that share the same {@code chunkId}, then append new ones.
     */
    public void upsertPartial(List<IndexedChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return;
        }
        for (IndexedChunk chunk : chunks) {
            String chunkId = chunk.chunk().chunkId();
            entries.removeIf(existing -> chunkId.equals(existing.chunk().chunkId()));
            entries.add(chunk);
        }
    }

    public void removeByChunkKeys(List<String> chunkKeys) {
        if (chunkKeys == null || chunkKeys.isEmpty()) {
            return;
        }
        entries.removeIf(existing -> chunkKeys.contains(existing.chunk().chunkId()));
    }

    @Override
    public List<ScoredChunk> search(float[] queryEmbedding, int topK, double minScore) {
        if (queryEmbedding == null || queryEmbedding.length == 0 || entries.isEmpty()) {
            return List.of();
        }

        List<ScoredChunk> scored = new ArrayList<>(entries.size());
        for (IndexedChunk entry : entries) {
            double score = VectorMath.cosineSimilarity(queryEmbedding, entry.embedding());
            if (score >= minScore) {
                scored.add(new ScoredChunk(entry.chunk(), score));
            }
        }

        scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed());
        if (scored.size() <= topK) {
            return List.copyOf(scored);
        }
        return List.copyOf(scored.subList(0, topK));
    }

    @Override
    public int size() {
        return entries.size();
    }

    @Override
    public boolean isReady() {
        return !entries.isEmpty();
    }
}
