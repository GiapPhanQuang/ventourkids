package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.model.AiKnowledgeChunkSourceType;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import com.ventourkids.features.aiassistant.util.VectorMath;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Caches FAQ question embeddings for semantic instant-answer matching.
 * Reads FAQ entries from ai_knowledge_chunk (sourceType=FAQ).
 */
@Service
@RequiredArgsConstructor
public class AiFaqEmbeddingCache {
    private final AiKnowledgeChunkRepository chunkRepository;
    private final OpenAiEmbeddingClient embeddingClient;

    private volatile List<IndexedFaq> indexedFaqs = List.of();

    public void refresh() {
        List<IndexedFaq> refreshed = new ArrayList<>();
        for (AiKnowledgeChunk chunk : chunkRepository.findBySourceTypeOrderBySortOrderAscQuestionAsc(
                AiKnowledgeChunkSourceType.FAQ)) {
            if (!chunk.isEnabled()) {
                continue;
            }
            refreshed.add(new IndexedFaq(chunk.getId(), chunk.getQuestion(), chunk.getAnswer(),
                    embeddingClient.embed(chunk.getQuestion())));
        }
        indexedFaqs = List.copyOf(refreshed);
    }

    public Optional<String> findBestAnswer(float[] queryEmbedding, double minScore) {
        ensureLoaded();
        if (queryEmbedding == null || queryEmbedding.length == 0 || indexedFaqs.isEmpty()) {
            return Optional.empty();
        }

        return indexedFaqs.stream()
                .map(indexed -> new ScoredFaq(indexed, VectorMath.cosineSimilarity(queryEmbedding, indexed.embedding())))
                .filter(scored -> scored.score() >= minScore)
                .max(Comparator.comparingDouble(ScoredFaq::score))
                .map(scored -> scored.faq().answer());
    }

    public void invalidate() {
        indexedFaqs = List.of();
    }

    private void ensureLoaded() {
        if (indexedFaqs.isEmpty()) {
            synchronized (this) {
                if (indexedFaqs.isEmpty()) {
                    refresh();
                }
            }
        }
    }

    private record IndexedFaq(UUID id, String question, String answer, float[] embedding) {
    }

    private record ScoredFaq(IndexedFaq faq, double score) {
    }
}
