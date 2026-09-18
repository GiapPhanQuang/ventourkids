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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Indexes the approved knowledge base into the vector store at application startup
 * and supports partial re-embed by chunk or by document {@code source_ref}.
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

    /**
     * Embed a single chunk (or remove it from the vector stores when disabled/missing).
     */
    public void reindexChunkKey(String chunkKey) {
        if (!StringUtils.hasText(chunkKey) || !openAiProperties.isConfigured()) {
            return;
        }
        Optional<KnowledgeChunk> chunk = knowledgeChunkService.loadIndexableChunkByKey(chunkKey);
        if (chunk.isEmpty()) {
            removeFromStores(List.of(chunkKey));
            log.info("Cleared embedding for knowledge chunk key={}", chunkKey);
            return;
        }
        embedPartial(List.of(chunk.get()), List.of());
        log.info("Partial reindex completed for chunk key={}", chunkKey);
    }

    /**
     * Embed all indexable chunks for a document {@code source_ref} and drop removed keys from memory.
     */
    public void reindexBySourceRef(String sourceRef, List<String> removedChunkKeys) {
        if (!StringUtils.hasText(sourceRef) || !openAiProperties.isConfigured()) {
            return;
        }
        List<String> removed = removedChunkKeys == null ? List.of() : removedChunkKeys;
        List<KnowledgeChunk> chunks = knowledgeChunkService.loadIndexableChunksBySourceRef(sourceRef);
        if (chunks.isEmpty()) {
            if (!removed.isEmpty()) {
                inMemoryVectorStore.removeByChunkKeys(removed);
            }
            log.info("No indexable chunks for sourceRef={}; removed {} stale memory entries",
                    sourceRef, removed.size());
            return;
        }
        embedPartial(chunks, removed);
        log.info("Partial reindex completed for sourceRef={} ({} chunks)", sourceRef, chunks.size());
    }

    public void reindexByDocumentMetadataId(UUID documentMetadataId, List<String> removedChunkKeys) {
        if (documentMetadataId == null || !openAiProperties.isConfigured()) {
            return;
        }
        List<String> removed = removedChunkKeys == null ? List.of() : removedChunkKeys;
        List<KnowledgeChunk> chunks = knowledgeChunkService.loadIndexableChunksByDocumentMetadataId(documentMetadataId);
        if (chunks.isEmpty()) {
            if (!removed.isEmpty()) {
                removeFromStores(removed);
            }
            log.info("No indexable chunks for documentMetadataId={}; removed {} stale entries",
                    documentMetadataId, removed.size());
            return;
        }
        embedPartial(chunks, removed);
        log.info("Partial reindex completed for documentMetadataId={} ({} chunks)",
                documentMetadataId, chunks.size());
    }

    private void embedPartial(List<KnowledgeChunk> chunks, List<String> removedChunkKeys) {
        try {
            List<IndexedChunk> indexedChunks = embedChunks(chunks);
            String embeddingModel = openAiProperties.embeddingModel();
            List<KnowledgeChunk> allApproved = knowledgeChunkService.loadApprovedKnowledgeChunks();
            String globalHash = vectorSnapshotService.computeContentHash(allApproved);
            AiVectorStoreMode mode = vectorStoreModeResolver.resolve(Math.max(1, allApproved.size()));

            if (!removedChunkKeys.isEmpty()) {
                inMemoryVectorStore.removeByChunkKeys(removedChunkKeys);
            }

            if (mode == AiVectorStoreMode.PGVECTOR) {
                embeddingRepository.saveEmbeddings(indexedChunks, globalHash, embeddingModel);
                embeddingRepository.stampContentHash(globalHash, embeddingModel);
            } else {
                inMemoryVectorStore.upsertPartial(indexedChunks);
            }
        } catch (AppException exception) {
            log.error("Failed partial knowledge reindex: {} ({})", exception.getMessage(), exception.getCode());
        }
    }

    private void removeFromStores(List<String> chunkKeys) {
        embeddingRepository.clearEmbeddings(chunkKeys);
        inMemoryVectorStore.removeByChunkKeys(chunkKeys);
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
        if (chunks.isEmpty()) {
            return List.of();
        }
        List<String> texts = chunks.stream().map(KnowledgeChunk::content).toList();
        List<float[]> embeddings = embeddingClient.embedAll(texts);
        if (embeddings.size() != chunks.size()) {
            throw new AppException("AI_SERVICE_UNAVAILABLE",
                    "Embedding count mismatch for knowledge chunks",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
        List<IndexedChunk> indexedChunks = new ArrayList<>(chunks.size());
        for (int index = 0; index < chunks.size(); index++) {
            indexedChunks.add(new IndexedChunk(chunks.get(index), embeddings.get(index)));
        }
        return indexedChunks;
    }
}
