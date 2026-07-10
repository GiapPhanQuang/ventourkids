package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.model.RagRetrievalResult;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import com.ventourkids.features.aiassistant.store.VectorStore;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Retrieves the most relevant knowledge base chunks for a user question.
 */
@Service
@RequiredArgsConstructor
public class RagRetrievalService {
    private final VectorStore vectorStore;
    private final OpenAiEmbeddingClient embeddingClient;
    private final AiProperties aiProperties;

    /**
     * Legacy strict retrieval — only chunks above grounded threshold.
     */
    public List<ScoredChunk> retrieve(String question) {
        return retrieveForGeneration(question).chunks();
    }

    /**
     * Two-tier embedding retrieval for LLM generation:
     * 1) chunks above {@code llmFloorThreshold}
     * 2) else top-K with relaxed floor {@code absoluteMinScore}
     */
    public RagRetrievalResult retrieveForGeneration(String question) {
        if (!vectorStore.isReady()) {
            throw new AppException("AI_KB_NOT_LOADED", "Knowledge base is not ready", HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (!StringUtils.hasText(question)) {
            return new RagRetrievalResult(List.of(), 0d);
        }

        AiProperties.Retrieval retrieval = aiProperties.retrieval();
        float[] queryEmbedding = embeddingClient.embed(question.trim());

        List<ScoredChunk> chunks = vectorStore.search(
                queryEmbedding,
                retrieval.topK(),
                retrieval.llmFloorThreshold()
        );
        if (!chunks.isEmpty()) {
            return new RagRetrievalResult(chunks, chunks.get(0).score());
        }

        List<ScoredChunk> relaxed = vectorStore.search(queryEmbedding, retrieval.topK(), 0d);
        if (!relaxed.isEmpty() && relaxed.get(0).score() >= retrieval.absoluteMinScore()) {
            return new RagRetrievalResult(relaxed, relaxed.get(0).score());
        }

        return new RagRetrievalResult(List.of(), 0d);
    }

    public String buildContext(List<ScoredChunk> scoredChunks) {
        return scoredChunks.stream()
                .map(scoredChunk -> scoredChunk.chunk().content())
                .collect(Collectors.joining("\n\n---\n\n"));
    }
}
