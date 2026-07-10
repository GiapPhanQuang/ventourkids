package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.dto.AiFaqEntryResponse;
import com.ventourkids.features.aiassistant.dto.CreateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.entity.AiFaqEntry;
import com.ventourkids.features.aiassistant.repository.AiFaqEntryRepository;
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

@Service
@RequiredArgsConstructor
public class AiFaqService {
    private final AiFaqEntryRepository faqEntryRepository;
    private final AiFaqEmbeddingCache faqEmbeddingCache;
    private final OpenAiEmbeddingClient embeddingClient;
    private final AiProperties aiProperties;

    @Transactional(readOnly = true)
    public List<AiFaqEntryResponse> listAll() {
        return faqEntryRepository.findAllByOrderBySortOrderAscQuestionAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AiFaqEntryResponse create(CreateAiFaqEntryRequest request) {
        AiFaqEntry entry = new AiFaqEntry();
        entry.setQuestion(request.question().trim());
        entry.setAnswer(request.answer().trim());
        entry.setEnabled(request.enabled());
        entry.setSortOrder(request.sortOrder());
        AiFaqEntryResponse response = toResponse(faqEntryRepository.save(entry));
        faqEmbeddingCache.invalidate();
        return response;
    }

    @Transactional
    public AiFaqEntryResponse update(UUID id, UpdateAiFaqEntryRequest request) {
        AiFaqEntry entry = getEntry(id);
        entry.setQuestion(request.question().trim());
        entry.setAnswer(request.answer().trim());
        entry.setEnabled(request.enabled());
        entry.setSortOrder(request.sortOrder());
        AiFaqEntryResponse response = toResponse(faqEntryRepository.save(entry));
        faqEmbeddingCache.invalidate();
        return response;
    }

    @Transactional
    public void delete(UUID id) {
        AiFaqEntry entry = getEntry(id);
        faqEntryRepository.delete(entry);
        faqEmbeddingCache.invalidate();
    }

    @Transactional(readOnly = true)
    public Optional<String> findInstantAnswer(String question) {
        if (!StringUtils.hasText(question)) {
            return Optional.empty();
        }

        String normalizedQuestion = normalizeQuestion(question);
        Optional<String> exactMatch = faqEntryRepository.findAllByOrderBySortOrderAscQuestionAsc().stream()
                .filter(AiFaqEntry::isEnabled)
                .filter(entry -> normalizeQuestion(entry.getQuestion()).equals(normalizedQuestion))
                .map(AiFaqEntry::getAnswer)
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

    private AiFaqEntry getEntry(UUID id) {
        return faqEntryRepository.findById(id)
                .orElseThrow(() -> new AppException("AI_FAQ_NOT_FOUND", "FAQ entry not found", HttpStatus.NOT_FOUND));
    }

    private AiFaqEntryResponse toResponse(AiFaqEntry entry) {
        return new AiFaqEntryResponse(
                entry.getId(),
                entry.getQuestion(),
                entry.getAnswer(),
                entry.isEnabled(),
                entry.getSortOrder(),
                entry.getUpdatedAt()
        );
    }

    private String normalizeQuestion(String value) {
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replaceAll("\\s+", " ");
    }
}
