package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.dto.AiKnowledgeChunkResponse;
import com.ventourkids.features.aiassistant.dto.CreateAiKnowledgeChunkRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiKnowledgeChunkRequest;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.model.AiKnowledgeChunkSourceType;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.event.AiKnowledgeReindexEvent;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AiKnowledgeChunkService {
    private static final Logger log = LoggerFactory.getLogger(AiKnowledgeChunkService.class);

    private final AiKnowledgeChunkRepository chunkRepository;
    private final KnowledgeChunkAudienceCodec audienceCodec;
    private final KnowledgeChunkingService chunkingService;
    private final AiProperties aiProperties;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public List<AiKnowledgeChunkResponse> listAll() {
        return chunkRepository.findAllByOrderBySortOrderAscSectionAscQuestionAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AiKnowledgeChunkResponse get(UUID id) {
        return toResponse(getEntity(id));
    }

    @Transactional
    public AiKnowledgeChunkResponse create(UUID actorId, CreateAiKnowledgeChunkRequest request) {
        String chunkKey = resolveChunkKey(request.chunkKey(), request.section());
        if (chunkRepository.existsByChunkKey(chunkKey)) {
            throw new AppException("AI_KB_CHUNK_KEY_EXISTS", "Chunk key already exists", HttpStatus.CONFLICT);
        }

        AiKnowledgeChunk chunk = new AiKnowledgeChunk();
        chunk.setChunkKey(chunkKey);
        applyRequest(chunk, request.section(), request.audience(), request.question(), request.answer(),
                request.enabled(), request.placeholder(), request.sortOrder());
        chunk.setSourceType(AiKnowledgeChunkSourceType.ADMIN);
        chunk.setUpdatedBy(actorId);

        AiKnowledgeChunkResponse response = toResponse(chunkRepository.save(chunk));
        triggerReindex();
        return response;
    }

    @Transactional
    public AiKnowledgeChunkResponse update(UUID id, UUID actorId, UpdateAiKnowledgeChunkRequest request) {
        AiKnowledgeChunk chunk = getEntity(id);
        applyRequest(chunk, request.section(), request.audience(), request.question(), request.answer(),
                request.enabled(), request.placeholder(), request.sortOrder());
        chunk.setUpdatedBy(actorId);

        AiKnowledgeChunkResponse response = toResponse(chunkRepository.save(chunk));
        triggerReindex();
        return response;
    }

    @Transactional
    public void delete(UUID id) {
        if (!chunkRepository.existsById(id)) {
            throw new AppException("AI_KB_CHUNK_NOT_FOUND", "Knowledge chunk not found", HttpStatus.NOT_FOUND);
        }
        chunkRepository.deleteById(id);
        triggerReindex();
    }

    @Transactional
    public int ensureSeededFromClasspath() {
        if (chunkRepository.count() > 0) {
            return 0;
        }
        List<KnowledgeChunk> parsed = chunkingService.loadClasspathMarkdownChunks();
        int saved = 0;
        for (KnowledgeChunk parsedChunk : parsed) {
            if (aiProperties.knowledgeBase().excludePlaceholders() && parsedChunk.placeholder()) {
                continue;
            }
            if (chunkRepository.existsByChunkKey(parsedChunk.chunkId())) {
                continue;
            }
            AiKnowledgeChunk entity = fromKnowledgeChunk(parsedChunk, AiKnowledgeChunkSourceType.SEED, null, null);
            chunkRepository.save(entity);
            saved++;
        }
        log.info("Seeded {} knowledge chunks from classpath markdown", saved);
        return saved;
    }

    @Transactional
    public int importFromMarkdown(
            List<String> lines,
            String sectionOverride,
            String sourceRef,
            UUID actorId) {
        List<KnowledgeChunk> parsed = chunkingService.parseMarkdown(lines, sectionOverride);
        if (StringUtils.hasText(sourceRef)) {
            chunkRepository.deleteBySourceRef(sourceRef);
        }

        int imported = 0;
        for (KnowledgeChunk parsedChunk : parsed) {
            if (aiProperties.knowledgeBase().excludePlaceholders() && parsedChunk.placeholder()) {
                continue;
            }
            String chunkKey = buildImportChunkKey(sourceRef, parsedChunk.chunkId());
            AiKnowledgeChunk entity = fromKnowledgeChunk(
                    new KnowledgeChunk(
                            chunkKey,
                            parsedChunk.section(),
                            parsedChunk.audience(),
                            parsedChunk.question(),
                            parsedChunk.answer(),
                            parsedChunk.content(),
                            parsedChunk.placeholder()
                    ),
                    AiKnowledgeChunkSourceType.IMPORT,
                    sourceRef,
                    actorId
            );
            chunkRepository.save(entity);
            imported++;
        }

        triggerReindex();
        return imported;
    }

    @Transactional
    public void deleteImportedChunks(String sourceRef) {
        if (!StringUtils.hasText(sourceRef)) {
            return;
        }
        chunkRepository.deleteBySourceRef(sourceRef);
        triggerReindex();
    }

    @Transactional(readOnly = true)
    public List<KnowledgeChunk> loadApprovedKnowledgeChunks() {
        return chunkRepository.findAllByEnabledTrueOrderBySortOrderAscSectionAscQuestionAsc().stream()
                .filter(chunk -> !aiProperties.knowledgeBase().excludePlaceholders() || !chunk.isPlaceholder())
                .map(this::toKnowledgeChunk)
                .toList();
    }

    private AiKnowledgeChunk getEntity(UUID id) {
        return chunkRepository.findById(id)
                .orElseThrow(() -> new AppException("AI_KB_CHUNK_NOT_FOUND", "Knowledge chunk not found", HttpStatus.NOT_FOUND));
    }

    private void applyRequest(
            AiKnowledgeChunk chunk,
            String section,
            List<String> audience,
            String question,
            String answer,
            boolean enabled,
            boolean placeholder,
            int sortOrder) {
        chunk.setSection(section.trim());
        chunk.setAudience(audienceCodec.encode(audience));
        chunk.setQuestion(question.trim());
        chunk.setAnswer(answer.trim());
        chunk.setEnabled(enabled);
        chunk.setPlaceholder(placeholder);
        chunk.setSortOrder(sortOrder);
    }

    private AiKnowledgeChunk fromKnowledgeChunk(
            KnowledgeChunk parsedChunk,
            String sourceType,
            String sourceRef,
            UUID actorId) {
        AiKnowledgeChunk entity = new AiKnowledgeChunk();
        entity.setChunkKey(parsedChunk.chunkId());
        entity.setSection(parsedChunk.section());
        entity.setAudience(audienceCodec.encode(parsedChunk.audience()));
        entity.setQuestion(parsedChunk.question());
        entity.setAnswer(parsedChunk.answer());
        entity.setEnabled(true);
        entity.setPlaceholder(parsedChunk.placeholder());
        entity.setSortOrder(0);
        entity.setSourceType(sourceType);
        entity.setSourceRef(sourceRef);
        entity.setUpdatedBy(actorId);
        return entity;
    }

    private KnowledgeChunk toKnowledgeChunk(AiKnowledgeChunk entity) {
        List<String> audience = audienceCodec.decode(entity.getAudience());
        String content = "[Section: " + entity.getSection() + " | Audience: " + String.join(", ", audience) + "]\n"
                + "Q: " + entity.getQuestion() + "\n"
                + "A: " + entity.getAnswer();
        return new KnowledgeChunk(
                entity.getChunkKey(),
                entity.getSection(),
                audience,
                entity.getQuestion(),
                entity.getAnswer(),
                content,
                entity.isPlaceholder()
        );
    }

    private String resolveChunkKey(String requestedKey, String section) {
        if (StringUtils.hasText(requestedKey)) {
            return requestedKey.trim().toLowerCase(Locale.ROOT);
        }
        String base = slugify(section);
        int index = 1;
        String candidate = base + "-" + String.format("%03d", index);
        while (chunkRepository.existsByChunkKey(candidate)) {
            index++;
            candidate = base + "-" + String.format("%03d", index);
        }
        return candidate;
    }

    private String buildImportChunkKey(String sourceRef, String originalChunkId) {
        String prefix = StringUtils.hasText(sourceRef) ? "import-" + sourceRef.substring(0, 8) + "-" : "import-";
        return prefix + originalChunkId;
    }

    private String slugify(String value) {
        String normalized = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        return normalized.isBlank() ? "chunk" : normalized;
    }

    private AiKnowledgeChunkResponse toResponse(AiKnowledgeChunk entity) {
        return new AiKnowledgeChunkResponse(
                entity.getId(),
                entity.getChunkKey(),
                entity.getSection(),
                audienceCodec.decode(entity.getAudience()),
                entity.getQuestion(),
                entity.getAnswer(),
                entity.isEnabled(),
                entity.isPlaceholder(),
                entity.getSortOrder(),
                entity.getSourceType(),
                entity.getUpdatedAt()
        );
    }

    private void triggerReindex() {
        triggerReindex(true);
    }

    private void triggerReindex(boolean force) {
        chunkRepository.flush();
        eventPublisher.publishEvent(new AiKnowledgeReindexEvent(force));
    }
}
