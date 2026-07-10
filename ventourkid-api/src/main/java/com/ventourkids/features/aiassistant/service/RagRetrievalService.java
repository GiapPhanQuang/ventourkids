package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.model.RagRetrievalResult;
import com.ventourkids.features.aiassistant.model.ScoredChunk;
import com.ventourkids.features.aiassistant.store.VectorStore;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Comparator;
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
    private final AiPolicyService aiPolicyService;
    private final AiChatRoleService chatRoleService;

    public List<ScoredChunk> retrieve(String question) {
        return retrieveForGeneration(question, null).chunks();
    }

    public RagRetrievalResult retrieveForGeneration(String question, AiQueryClientContext context) {
        if (!vectorStore.isReady()) {
            throw new AppException("AI_KB_NOT_LOADED", "Knowledge base is not ready", HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (!StringUtils.hasText(question)) {
            return new RagRetrievalResult(List.of(), 0d);
        }

        AiProperties.Retrieval retrieval = aiProperties.retrieval();
        boolean roleBased = aiPolicyService.roleBasedContextEnabled(context);
        int searchPool = roleBased ? Math.max(retrieval.topK() * 4, retrieval.topK()) : retrieval.topK();

        float[] queryEmbedding = embeddingClient.embed(question.trim());

        List<ScoredChunk> chunks = rankByAudience(
                filterByAudience(
                        vectorStore.search(queryEmbedding, searchPool, retrieval.llmFloorThreshold()),
                        context,
                        roleBased
                ),
                context,
                roleBased
        );
        if (!chunks.isEmpty()) {
            return new RagRetrievalResult(limitTopK(chunks, retrieval.topK()), chunks.get(0).score());
        }

        List<ScoredChunk> relaxed = rankByAudience(
                filterByAudience(
                        vectorStore.search(queryEmbedding, searchPool, 0d),
                        context,
                        roleBased
                ),
                context,
                roleBased
        );
        if (!relaxed.isEmpty() && relaxed.get(0).score() >= retrieval.absoluteMinScore()) {
            return new RagRetrievalResult(limitTopK(relaxed, retrieval.topK()), relaxed.get(0).score());
        }

        return new RagRetrievalResult(List.of(), 0d);
    }

    public String buildContext(List<ScoredChunk> scoredChunks) {
        return scoredChunks.stream()
                .map(scoredChunk -> scoredChunk.chunk().content())
                .collect(Collectors.joining("\n\n---\n\n"));
    }

    private List<ScoredChunk> filterByAudience(
            List<ScoredChunk> chunks,
            AiQueryClientContext context,
            boolean roleBased) {
        if (!roleBased || context == null) {
            return chunks;
        }
        return chunks.stream()
                .filter(chunk -> chatRoleService.isChunkAccessible(
                        chunk.chunk().audience(),
                        context.audience(),
                        true
                ))
                .toList();
    }

    private List<ScoredChunk> rankByAudience(
            List<ScoredChunk> chunks,
            AiQueryClientContext context,
            boolean roleBased) {
        if (!roleBased || context == null || chunks.isEmpty()) {
            return chunks;
        }
        return chunks.stream()
                .sorted(Comparator.comparingDouble((ScoredChunk chunk) ->
                        chunk.score() + chatRoleService.audienceScoreBoost(
                                chunk.chunk().audience(),
                                context.audience()
                        )
                ).reversed())
                .toList();
    }

    private List<ScoredChunk> limitTopK(List<ScoredChunk> chunks, int topK) {
        if (chunks.size() <= topK) {
            return chunks;
        }
        return chunks.stream()
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .limit(topK)
                .toList();
    }
}
