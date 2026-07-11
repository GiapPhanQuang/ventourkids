package com.ventourkids.features.aiassistant.store;

import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * PostgreSQL pgvector-backed vector store (embeddings on {@code ai_knowledge_chunk.embedding}).
 */
@Component
public class PgVectorStore implements VectorStore {
    private final KnowledgeChunkEmbeddingRepository embeddingRepository;

    public PgVectorStore(KnowledgeChunkEmbeddingRepository embeddingRepository) {
        this.embeddingRepository = embeddingRepository;
    }

    @Override
    public void upsertAll(List<IndexedChunk> chunks) {
        // Persistence is handled by KnowledgeBaseIndexer via KnowledgeChunkEmbeddingRepository.
    }

    @Override
    public List<ScoredChunk> search(float[] queryEmbedding, int topK, double minScore) {
        if (queryEmbedding == null || queryEmbedding.length == 0) {
            return List.of();
        }
        return embeddingRepository.search(queryEmbedding, topK, minScore);
    }

    @Override
    public int size() {
        return embeddingRepository.countIndexedEmbeddings();
    }

    @Override
    public boolean isReady() {
        return size() > 0;
    }
}
