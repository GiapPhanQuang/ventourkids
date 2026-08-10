package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.dto.AiFaqEntryResponse;
import com.ventourkids.features.aiassistant.dto.CreateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.event.AiKnowledgeReindexEvent;
import com.ventourkids.features.aiassistant.model.AiKnowledgeChunkSourceType;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import com.ventourkids.integration.openai.OpenAiEmbeddingClient;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.ventourkids.features.aiassistant.service.KnowledgeChunkAudienceCodec.ALL_AUDIENCES;

@Service
@RequiredArgsConstructor
public class AiFaqService {
    private static final String FAQ_SECTION = "FAQ";
    private static final Map<String, String> QUESTION_ALIASES = Map.of(
            // Parent suggested chips → canonical KB/FAQ questions
            "toi lien ket tai khoan con nhu the nao?", "lam sao de lien ket tai khoan voi con?",
            "toi lien ket tai khoan con nhu the nao", "lam sao de lien ket tai khoan voi con?",
            "lam sao de lien ket tai khoan con?", "lam sao de lien ket tai khoan voi con?",
            "khi con di tour toi xem duoc nhung gi?", "sau khi lien ket, phu huynh xem duoc gi ve con?",
            "khi con di tour toi xem duoc nhung gi", "sau khi lien ket, phu huynh xem duoc gi ve con?",
            "quyen rieng tu cua con duoc bao ve ra sao?", "nguyen tac bao mat va uy quyen co ban la gi?",
            "quyen rieng tu cua con duoc bao ve ra sao", "nguyen tac bao mat va uy quyen co ban la gi?"
    );

    private final AiKnowledgeChunkRepository chunkRepository;
    private final KnowledgeChunkAudienceCodec audienceCodec;
    private final AiFaqEmbeddingCache faqEmbeddingCache;
    private final OpenAiEmbeddingClient embeddingClient;
    private final AiProperties aiProperties;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<AiFaqEntryResponse> listAll() {
        return chunkRepository.findBySourceTypeOrderBySortOrderAscQuestionAsc(AiKnowledgeChunkSourceType.FAQ).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AiFaqEntryResponse create(CreateAiFaqEntryRequest request) {
        UUID id = UUID.randomUUID();
        AiKnowledgeChunk chunk = new AiKnowledgeChunk();
        chunk.setId(id);
        chunk.setSourceType(AiKnowledgeChunkSourceType.FAQ);
        chunk.setChunkKey("faq-" + id);
        chunk.setSourceRef(id.toString());
        chunk.setSection(FAQ_SECTION);
        chunk.setAudience(audienceCodec.encode(KnowledgeChunkAudienceCodec.ALL_AUDIENCES));
        applyRequest(chunk, request.question(), request.answer(), request.enabled(), request.sortOrder());

        AiFaqEntryResponse response = toResponse(chunkRepository.save(chunk));
        faqEmbeddingCache.invalidate();
        triggerReindex();
        return response;
    }

    @Transactional
    public AiFaqEntryResponse update(UUID id, UpdateAiFaqEntryRequest request) {
        AiKnowledgeChunk chunk = getChunk(id);
        applyRequest(chunk, request.question(), request.answer(), request.enabled(), request.sortOrder());

        AiFaqEntryResponse response = toResponse(chunkRepository.save(chunk));
        faqEmbeddingCache.invalidate();
        triggerReindex();
        return response;
    }

    @Transactional
    public void delete(UUID id) {
        AiKnowledgeChunk chunk = getChunk(id);
        chunkRepository.delete(chunk);
        faqEmbeddingCache.invalidate();
        triggerReindex();
    }

    @Transactional(readOnly = true)
    public Optional<String> findInstantAnswer(String question) {
        if (!StringUtils.hasText(question)) {
            return Optional.empty();
        }

        String normalizedQuestion = canonicalizeQuestion(question);
        Optional<String> exactMatch = chunkRepository
                .findBySourceTypeOrderBySortOrderAscQuestionAsc(AiKnowledgeChunkSourceType.FAQ).stream()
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

    private void applyRequest(
            AiKnowledgeChunk chunk,
            String question,
            String answer,
            boolean enabled,
            int sortOrder) {
        chunk.setQuestion(question.trim());
        chunk.setAnswer(answer.trim());
        chunk.setEnabled(enabled);
        chunk.setSortOrder(sortOrder);
    }

    private AiKnowledgeChunk getChunk(UUID id) {
        AiKnowledgeChunk chunk = chunkRepository.findById(id)
                .orElseThrow(() -> new AppException("AI_FAQ_NOT_FOUND", "FAQ entry not found", HttpStatus.NOT_FOUND));
        if (!AiKnowledgeChunkSourceType.FAQ.equals(chunk.getSourceType())) {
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

    private void triggerReindex() {
        chunkRepository.flush();
        eventPublisher.publishEvent(AiKnowledgeReindexEvent.full(true));
    }

    private String canonicalizeQuestion(String value) {
        String normalized = normalizeQuestion(value);
        return QUESTION_ALIASES.getOrDefault(normalized, normalized);
    }

    private String normalizeQuestion(String value) {
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replaceAll("\\s+", " ");
    }
}
