package com.ventourkids.features.aiassistant.store;

import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Routes vector operations to in-memory or pgvector based on {@link AiVectorStoreModeResolver}.
 */
@Component
@Primary
public class RoutingVectorStore implements VectorStore {
    private final InMemoryVectorStore inMemoryVectorStore;
    private final PgVectorStore pgVectorStore;
    private final AiVectorStoreModeResolver modeResolver;
    private final KnowledgeChunkEmbeddingRepository embeddingRepository;

    public RoutingVectorStore(
            InMemoryVectorStore inMemoryVectorStore,
            PgVectorStore pgVectorStore,
            AiVectorStoreModeResolver modeResolver,
            KnowledgeChunkEmbeddingRepository embeddingRepository) {
        this.inMemoryVectorStore = inMemoryVectorStore;
        this.pgVectorStore = pgVectorStore;
        this.modeResolver = modeResolver;
        this.embeddingRepository = embeddingRepository;
    }

    @Override
    public void upsertAll(List<IndexedChunk> chunks) {
        if (activeMode() == AiVectorStoreMode.PGVECTOR) {
            return;
        }
        inMemoryVectorStore.upsertAll(chunks);
    }

    @Override
    public List<ScoredChunk> search(float[] queryEmbedding, int topK, double minScore) {
        if (activeMode() == AiVectorStoreMode.PGVECTOR) {
            return pgVectorStore.search(queryEmbedding, topK, minScore);
        }
        return inMemoryVectorStore.search(queryEmbedding, topK, minScore);
    }

    @Override
    public int size() {
        if (activeMode() == AiVectorStoreMode.PGVECTOR) {
            return pgVectorStore.size();
        }
        return inMemoryVectorStore.size();
    }

    @Override
    public boolean isReady() {
        if (activeMode() == AiVectorStoreMode.PGVECTOR) {
            return pgVectorStore.isReady();
        }
        return inMemoryVectorStore.isReady();
    }

    public AiVectorStoreMode activeMode() {
        return modeResolver.resolve(embeddingRepository.countIndexableChunks());
    }
}
