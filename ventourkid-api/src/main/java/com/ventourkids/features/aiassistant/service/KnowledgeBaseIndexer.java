package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.model.IndexedChunk;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.store.VectorStore;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import com.ventourkids.integration.openai.OpenAiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Indexes the approved knowledge base into the local vector store at application startup.
 */
@Component
public class KnowledgeBaseIndexer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseIndexer.class);

    private final KnowledgeChunkingService chunkingService;
    private final OpenAiEmbeddingClient embeddingClient;
    private final VectorStore vectorStore;
    private final OpenAiProperties openAiProperties;
    private final AiProperties aiProperties;
    private final VectorSnapshotService vectorSnapshotService;

    public KnowledgeBaseIndexer(
            KnowledgeChunkingService chunkingService,
            OpenAiEmbeddingClient embeddingClient,
            VectorStore vectorStore,
            OpenAiProperties openAiProperties,
            AiProperties aiProperties,
            VectorSnapshotService vectorSnapshotService) {
        this.chunkingService = chunkingService;
        this.embeddingClient = embeddingClient;
        this.vectorStore = vectorStore;
        this.openAiProperties = openAiProperties;
        this.aiProperties = aiProperties;
        this.vectorSnapshotService = vectorSnapshotService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!openAiProperties.isConfigured()) {
            log.warn("OpenAI API key is not configured. AI knowledge base indexing skipped.");
            return;
        }

        List<KnowledgeChunk> chunks = chunkingService.loadApprovedChunks();
        if (chunks.isEmpty()) {
            log.error("No approved knowledge chunks found. AI assistant will be unavailable.");
            return;
        }

        String contentHash = vectorSnapshotService.computeContentHash(chunks);
        String embeddingModel = openAiProperties.embeddingModel();

        Optional<List<IndexedChunk>> cached = vectorSnapshotService.loadIfValid(contentHash, embeddingModel);
        if (cached.isPresent()) {
            vectorStore.upsertAll(cached.get());
            log.info("Using cached vector snapshot for {} approved knowledge chunks", cached.get().size());
            return;
        }

        try {
            List<IndexedChunk> indexedChunks = new ArrayList<>(chunks.size());
            for (KnowledgeChunk chunk : chunks) {
                float[] embedding = embeddingClient.embed(chunk.content());
                indexedChunks.add(new IndexedChunk(chunk, embedding));
            }

            vectorStore.upsertAll(indexedChunks);
            vectorSnapshotService.save(contentHash, embeddingModel, indexedChunks);
            log.info("Indexed {} approved knowledge chunks into local vector store (topK={}, threshold={})",
                    indexedChunks.size(),
                    aiProperties.retrieval().topK(),
                    aiProperties.retrieval().similarityThreshold());
        } catch (AppException exception) {
            log.error("Failed to index knowledge base: {} ({})", exception.getMessage(), exception.getCode());
        }
    }
}
