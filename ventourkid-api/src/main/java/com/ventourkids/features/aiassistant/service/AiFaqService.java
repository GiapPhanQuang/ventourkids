package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.dto.AiFaqEntryResponse;
import com.ventourkids.features.aiassistant.dto.CreateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiFaqEntryRequest;
import com.ventourkids.features.aiassistant.entity.AiFaqEntry;
import com.ventourkids.features.aiassistant.repository.AiFaqEntryRepository;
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
        return toResponse(faqEntryRepository.save(entry));
    }

    @Transactional
    public AiFaqEntryResponse update(UUID id, UpdateAiFaqEntryRequest request) {
        AiFaqEntry entry = getEntry(id);
        entry.setQuestion(request.question().trim());
        entry.setAnswer(request.answer().trim());
        entry.setEnabled(request.enabled());
        entry.setSortOrder(request.sortOrder());
        return toResponse(faqEntryRepository.save(entry));
    }

    @Transactional
    public void delete(UUID id) {
        AiFaqEntry entry = getEntry(id);
        faqEntryRepository.delete(entry);
    }

    @Transactional(readOnly = true)
    public Optional<String> findInstantAnswer(String question) {
        if (!StringUtils.hasText(question)) {
            return Optional.empty();
        }
        String normalizedQuestion = normalizeQuestion(question);
        return faqEntryRepository.findAllByOrderBySortOrderAscQuestionAsc().stream()
                .filter(AiFaqEntry::isEnabled)
                .filter(entry -> normalizeQuestion(entry.getQuestion()).equals(normalizedQuestion))
                .map(AiFaqEntry::getAnswer)
                .findFirst();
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
                .replaceAll("\\s+", " ");
    }
}
