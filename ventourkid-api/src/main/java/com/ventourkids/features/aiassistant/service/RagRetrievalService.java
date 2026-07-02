package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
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

    public List<ScoredChunk> retrieve(String question) {
        if (!vectorStore.isReady()) {
            throw new AppException("AI_KB_NOT_LOADED", "Knowledge base is not ready", HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (!StringUtils.hasText(question)) {
            return List.of();
        }

        float[] queryEmbedding = embeddingClient.embed(question.trim());
        return vectorStore.search(
                queryEmbedding,
                aiProperties.retrieval().topK(),
                aiProperties.retrieval().similarityThreshold()
        );
    }

    public String buildContext(List<ScoredChunk> scoredChunks) {
        return scoredChunks.stream()
                .map(scoredChunk -> scoredChunk.chunk().content())
                .collect(Collectors.joining("\n\n---\n\n"));
    }
}
