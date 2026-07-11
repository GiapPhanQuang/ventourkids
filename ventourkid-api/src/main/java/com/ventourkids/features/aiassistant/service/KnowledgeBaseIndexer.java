package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.store.AiVectorStoreMode;
import com.ventourkids.features.aiassistant.store.AiVectorStoreModeResolver;
import com.ventourkids.features.aiassistant.store.InMemoryVectorStore;
import com.ventourkids.features.aiassistant.store.KnowledgeChunkEmbeddingRepository;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import com.ventourkids.integration.openai.OpenAiProperties;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Indexes the approved knowledge base into the vector store at application startup.
 */
@Component
@RequiredArgsConstructor
public class KnowledgeBaseIndexer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseIndexer.class);

    private final KnowledgeChunkingService chunkingService;
    private final AiKnowledgeChunkService knowledgeChunkService;
    private final OpenAiEmbeddingClient embeddingClient;
    private final InMemoryVectorStore inMemoryVectorStore;
    private final OpenAiProperties openAiProperties;
    private final AiProperties aiProperties;
    private final VectorSnapshotService vectorSnapshotService;
    private final AiVectorStoreModeResolver vectorStoreModeResolver;
    private final KnowledgeChunkEmbeddingRepository embeddingRepository;

    @Override
    public void run(ApplicationArguments args) {
        reindex(false);
    }

    public void reindex() {
        reindex(true);
    }

    public void reindex(boolean force) {
        if (!openAiProperties.isConfigured()) {
            log.warn("OpenAI API key is not configured. AI knowledge base indexing skipped.");
            return;
        }

        knowledgeChunkService.ensureSeededFromClasspath();

        List<KnowledgeChunk> chunks = knowledgeChunkService.loadApprovedKnowledgeChunks();
        if (chunks.isEmpty()) {
            log.warn("No enabled knowledge chunks in database; falling back to classpath markdown for indexing.");
            chunks = new ArrayList<>(chunkingService.loadClasspathMarkdownChunks());
        }
        if (chunks.isEmpty()) {
            log.error("No approved knowledge chunks found. AI assistant will be unavailable.");
            return;
        }

        String contentHash = vectorSnapshotService.computeContentHash(chunks);
        String embeddingModel = openAiProperties.embeddingModel();
        AiVectorStoreMode mode = vectorStoreModeResolver.resolve(chunks.size());

        if (mode == AiVectorStoreMode.PGVECTOR) {
            reindexPgVector(chunks, contentHash, embeddingModel, force);
        } else {
            reindexInMemory(chunks, contentHash, embeddingModel, force);
        }
    }

    private void reindexPgVector(List<KnowledgeChunk> chunks, String contentHash, String embeddingModel, boolean force) {
        if (!force && embeddingRepository.isIndexCurrent(contentHash, embeddingModel)) {
            log.info("Using pgvector embeddings for {} approved knowledge chunks (hash={}, model={})",
                    chunks.size(), contentHash, embeddingModel);
            return;
        }

        if (!force && aiProperties.vectorStore().snapshotFallback()) {
            Optional<List<IndexedChunk>> cached = vectorSnapshotService.loadIfValid(contentHash, embeddingModel);
            if (cached.isPresent()) {
                embeddingRepository.saveEmbeddings(cached.get(), contentHash, embeddingModel);
                log.info("Restored {} knowledge chunk embeddings from JSON snapshot into pgvector",
                        cached.get().size());
                return;
            }
        }

        try {
            List<IndexedChunk> indexedChunks = embedChunks(chunks);
            embeddingRepository.saveEmbeddings(indexedChunks, contentHash, embeddingModel);
            vectorSnapshotService.save(contentHash, embeddingModel, indexedChunks);
            log.info("Indexed {} approved knowledge chunks into pgvector (topK={}, threshold={})",
                    indexedChunks.size(),
                    aiProperties.retrieval().topK(),
                    aiProperties.retrieval().similarityThreshold());
        } catch (AppException exception) {
            log.error("Failed to index knowledge base into pgvector: {} ({})",
                    exception.getMessage(), exception.getCode());
        }
    }

    private void reindexInMemory(List<KnowledgeChunk> chunks, String contentHash, String embeddingModel, boolean force) {
        if (!force) {
            Optional<List<IndexedChunk>> cached = vectorSnapshotService.loadIfValid(contentHash, embeddingModel);
            if (cached.isPresent()) {
                inMemoryVectorStore.upsertAll(cached.get());
                log.info("Using cached vector snapshot for {} approved knowledge chunks", cached.get().size());
                return;
            }
        }

        try {
            List<IndexedChunk> indexedChunks = embedChunks(chunks);
            inMemoryVectorStore.upsertAll(indexedChunks);
            vectorSnapshotService.save(contentHash, embeddingModel, indexedChunks);
            log.info("Indexed {} approved knowledge chunks into in-memory vector store (topK={}, threshold={})",
                    indexedChunks.size(),
                    aiProperties.retrieval().topK(),
                    aiProperties.retrieval().similarityThreshold());
        } catch (AppException exception) {
            log.error("Failed to index knowledge base: {} ({})", exception.getMessage(), exception.getCode());
        }
    }

    private List<IndexedChunk> embedChunks(List<KnowledgeChunk> chunks) {
        List<IndexedChunk> indexedChunks = new ArrayList<>(chunks.size());
        for (KnowledgeChunk chunk : chunks) {
            float[] embedding = embeddingClient.embed(chunk.content());
            indexedChunks.add(new IndexedChunk(chunk, embedding));
        }
        return indexedChunks;
    }
}
