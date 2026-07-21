package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.dto.AiFaqEntryResponse;
import com.ventourkids.features.aiassistant.dto.CreateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages FAQ knowledge chunks (sourceType=FAQ in ai_knowledge_chunk).
 * Replaces legacy AiFaqEntry/AiFaqEntryRepository which were tied to dropped table.
 */
@Service
@RequiredArgsConstructor
public class AiFaqService {
    private static final String SOURCE_TYPE_FAQ = "FAQ";

    private final AiKnowledgeChunkRepository chunkRepository;
    private final AiFaqEmbeddingCache faqEmbeddingCache;
    private final OpenAiEmbeddingClient embeddingClient;
    private final AiProperties aiProperties;

    @Transactional(readOnly = true)
    public List<AiFaqEntryResponse> listAll() {
        return chunkRepository.findBySourceTypeOrderBySortOrderAscQuestionAsc(SOURCE_TYPE_FAQ).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AiFaqEntryResponse create(CreateAiFaqEntryRequest request) {
        AiKnowledgeChunk chunk = new AiKnowledgeChunk();
        chunk.setSourceType(SOURCE_TYPE_FAQ);
        chunk.setChunkKey("faq-" + UUID.randomUUID());
        chunk.setSection("FAQ");
        chunk.setAudience("ALL");
        chunk.setQuestion(request.question().trim());
        chunk.setAnswer(request.answer().trim());
        chunk.setEnabled(request.enabled());
        chunk.setSortOrder(request.sortOrder());
        AiFaqEntryResponse response = toResponse(chunkRepository.save(chunk));
        faqEmbeddingCache.invalidate();
        return response;
    }

    @Transactional
    public AiFaqEntryResponse update(UUID id, UpdateAiFaqEntryRequest request) {
        AiKnowledgeChunk chunk = getChunk(id);
        chunk.setQuestion(request.question().trim());
        chunk.setAnswer(request.answer().trim());
        chunk.setEnabled(request.enabled());
        chunk.setSortOrder(request.sortOrder());
        AiFaqEntryResponse response = toResponse(chunkRepository.save(chunk));
        faqEmbeddingCache.invalidate();
        return response;
    }

    @Transactional
    public void delete(UUID id) {
        AiKnowledgeChunk chunk = getChunk(id);
        chunkRepository.delete(chunk);
        faqEmbeddingCache.invalidate();
    }

    @Transactional(readOnly = true)
    public Optional<String> findInstantAnswer(String question) {
        if (!StringUtils.hasText(question)) {
            return Optional.empty();
        }

        String normalizedQuestion = normalizeQuestion(question);
        Optional<String> exactMatch = chunkRepository.findBySourceTypeOrderBySortOrderAscQuestionAsc(SOURCE_TYPE_FAQ).stream()
                .filter(AiKnowledgeChunk::isEnabled)
                .filter(chunk -> normalizeQuestion(chunk.getQuestion()).equals(normalizedQuestion))
                .map(AiKnowledgeChunk::getAnswer)
                .findFirst();
        if (exactMatch.isPresent()) {
            return exactMatch;
        }

        float[] queryEmbedding = embeddingClient.embed(question.trim());
        return faqEmbeddingCache.findBestAnswer(
                queryEmbedding,
                aiProperties.retrieval().faqSimilarityThreshold()
        );
    }

    private AiKnowledgeChunk getChunk(UUID id) {
        AiKnowledgeChunk chunk = chunkRepository.findById(id)
                .orElseThrow(() -> new AppException("AI_FAQ_NOT_FOUND", "FAQ entry not found", HttpStatus.NOT_FOUND));
        if (!SOURCE_TYPE_FAQ.equals(chunk.getSourceType())) {
            throw new AppException("AI_FAQ_NOT_FOUND", "FAQ entry not found", HttpStatus.NOT_FOUND);
        }
        return chunk;
    }

    private AiFaqEntryResponse toResponse(AiKnowledgeChunk chunk) {
        return new AiFaqEntryResponse(
                chunk.getId(),
                chunk.getQuestion(),
                chunk.getAnswer(),
                chunk.isEnabled(),
                chunk.getSortOrder(),
                chunk.getUpdatedAt()
        );
    }

    private String normalizeQuestion(String value) {
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replaceAll("\\s+", " ");
    }
}
