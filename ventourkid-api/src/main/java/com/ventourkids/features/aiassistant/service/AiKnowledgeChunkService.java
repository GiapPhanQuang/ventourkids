package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.dto.AiKnowledgeChunkResponse;
import com.ventourkids.features.aiassistant.dto.CreateAiKnowledgeChunkRequest;
import com.ventourkids.features.aiassistant.dto.UpdateAiKnowledgeChunkRequest;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeChunk;
import com.ventourkids.features.aiassistant.event.AiKnowledgeReindexEvent;
import com.ventourkids.features.aiassistant.model.AiKnowledgeChunkSourceType;
import com.ventourkids.features.aiassistant.model.KnowledgeChunk;
import com.ventourkids.features.aiassistant.repository.AiKnowledgeChunkRepository;
import com.ventourkids.features.identity.entity.DocumentMetadata;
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
import java.util.Optional;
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
        triggerChunkReindex(chunkKey);
        return response;
    }

    @Transactional
    public AiKnowledgeChunkResponse update(UUID id, UUID actorId, UpdateAiKnowledgeChunkRequest request) {
        AiKnowledgeChunk chunk = getEntity(id);
        String chunkKey = chunk.getChunkKey();
        applyRequest(chunk, request.section(), request.audience(), request.question(), request.answer(),
                request.enabled(), request.placeholder(), request.sortOrder());
        chunk.setUpdatedBy(actorId);

        AiKnowledgeChunkResponse response = toResponse(chunkRepository.save(chunk));
        triggerChunkReindex(chunkKey);
        return response;
    }

    @Transactional
    public void delete(UUID id) {
        AiKnowledgeChunk chunk = getEntity(id);
        String chunkKey = chunk.getChunkKey();
        chunkRepository.deleteById(id);
        triggerChunkRemove(chunkKey);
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
        return importFromMarkdown(lines, sectionOverride, sourceRef, actorId, null);
    }

    @Transactional
    public int importFromMarkdown(
            List<String> lines,
            String sectionOverride,
            String sourceRef,
            UUID actorId,
            DocumentMetadata documentMetadata) {
        if (!StringUtils.hasText(sourceRef)) {
            throw new AppException("AI_KB_SOURCE_REF_REQUIRED", "sourceRef is required for markdown import",
                    HttpStatus.BAD_REQUEST);
        }
        String normalizedSourceRef = normalizeSourceRef(sourceRef);
        List<KnowledgeChunk> parsed = chunkingService.parseMarkdown(lines, sectionOverride);

        List<String> removedKeys = chunkRepository.findBySourceRef(normalizedSourceRef).stream()
                .map(AiKnowledgeChunk::getChunkKey)
                .toList();
        chunkRepository.deleteBySourceRef(normalizedSourceRef);
        // Ensure deletes are flushed before inserts — avoids unique collisions on re-import.
        chunkRepository.flush();

        int imported = 0;
        for (KnowledgeChunk parsedChunk : parsed) {
            if (aiProperties.knowledgeBase().excludePlaceholders() && parsedChunk.placeholder()) {
                continue;
            }
            String chunkKey = buildImportChunkKey(normalizedSourceRef, parsedChunk.chunkId());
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
                    normalizedSourceRef,
                    documentMetadata,
                    actorId
            );
            chunkRepository.save(entity);
            imported++;
        }

        triggerSourceReindex(normalizedSourceRef, removedKeys);
        return imported;
    }

    @Transactional
    public void deleteImportedChunks(String sourceRef) {
        if (!StringUtils.hasText(sourceRef)) {
            return;
        }
        String normalizedSourceRef = normalizeSourceRef(sourceRef);
        List<String> removedKeys = chunkRepository.findBySourceRef(normalizedSourceRef).stream()
                .map(AiKnowledgeChunk::getChunkKey)
                .toList();
        chunkRepository.deleteBySourceRef(normalizedSourceRef);
        triggerSourceReindex(normalizedSourceRef, removedKeys);
    }

    @Transactional
    public void deleteImportedChunksByDocumentMetadataId(UUID documentMetadataId) {
        if (documentMetadataId == null) {
            return;
        }
        List<String> removedKeys = chunkRepository.findByDocumentMetadata_Id(documentMetadataId).stream()
                .map(AiKnowledgeChunk::getChunkKey)
                .toList();
        chunkRepository.deleteByDocumentMetadata_Id(documentMetadataId);
        removedKeys.forEach(this::triggerChunkRemove);
    }

    @Transactional(readOnly = true)
    public List<KnowledgeChunk> loadApprovedKnowledgeChunks() {
        return chunkRepository.findAllByEnabledTrueOrderBySortOrderAscSectionAscQuestionAsc().stream()
                .filter(this::isIndexable)
                .map(this::toKnowledgeChunk)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<KnowledgeChunk> loadIndexableChunkByKey(String chunkKey) {
        return chunkRepository.findByChunkKey(chunkKey)
                .filter(chunk -> chunk.isEnabled() && isIndexable(chunk))
                .map(this::toKnowledgeChunk);
    }

    @Transactional(readOnly = true)
    public List<KnowledgeChunk> loadIndexableChunksBySourceRef(String sourceRef) {
        return chunkRepository.findBySourceRef(normalizeSourceRef(sourceRef)).stream()
                .filter(chunk -> chunk.isEnabled() && isIndexable(chunk))
                .map(this::toKnowledgeChunk)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<KnowledgeChunk> loadIndexableChunksByDocumentMetadataId(UUID documentMetadataId) {
        if (documentMetadataId == null) {
            return List.of();
        }
        return chunkRepository.findByDocumentMetadata_Id(documentMetadataId).stream()
                .filter(chunk -> chunk.isEnabled() && isIndexable(chunk))
                .map(this::toKnowledgeChunk)
                .toList();
    }

    /**
     * Stable document label for imports: slug of file stem (e.g. {@code Parent_FAQ.md} → {@code parent-faq}).
     */
    public static String normalizeSourceRef(String sourceRef) {
        if (!StringUtils.hasText(sourceRef)) {
            return "";
        }
        String trimmed = sourceRef.trim();
        String withoutExt = trimmed.toLowerCase(Locale.ROOT).endsWith(".md")
                ? trimmed.substring(0, trimmed.length() - 3)
                : trimmed;
        String slug = java.text.Normalizer.normalize(withoutExt, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (slug.length() > 64) {
            slug = slug.substring(0, 64).replaceAll("-$", "");
        }
        return slug.isBlank() ? "import" : slug;
    }

    private boolean isIndexable(AiKnowledgeChunk chunk) {
        return !aiProperties.knowledgeBase().excludePlaceholders() || !chunk.isPlaceholder();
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
        return fromKnowledgeChunk(parsedChunk, sourceType, sourceRef, null, actorId);
    }

    private AiKnowledgeChunk fromKnowledgeChunk(
            KnowledgeChunk parsedChunk,
            String sourceType,
            String sourceRef,
            DocumentMetadata documentMetadata,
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
        entity.setDocumentMetadata(documentMetadata);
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

    /**
     * Build a unique {@code chunk_key} within the 64-char DB limit.
     * When {@code import-{sourceRef}-{originalChunkId}} is too long, keep the
     * <em>end</em> of {@code originalChunkId} (contains {@code -001}/{@code -002}…)
     * so sequential chunks from the same long section do not collide.
     */
    private String buildImportChunkKey(String sourceRef, String originalChunkId) {
        String safeOriginal = StringUtils.hasText(originalChunkId) ? originalChunkId : "chunk";
        String prefix = "import-" + sourceRef + "-";
        String key = prefix + safeOriginal;
        if (key.length() <= 64) {
            return key;
        }

        int maxOriginal = 64 - prefix.length();
        if (maxOriginal < 8) {
            // sourceRef itself is very long: fall back to hashed compact key
            String compact = "i-" + shortHash(sourceRef) + "-" + shortHash(safeOriginal);
            return compact.length() <= 64 ? compact : compact.substring(0, 64);
        }

        String trimmedOriginal = safeOriginal.length() <= maxOriginal
                ? safeOriginal
                : safeOriginal.substring(safeOriginal.length() - maxOriginal).replaceFirst("^-+", "");
        if (!StringUtils.hasText(trimmedOriginal)) {
            trimmedOriginal = shortHash(safeOriginal);
        }
        String candidate = prefix + trimmedOriginal;
        return candidate.length() <= 64 ? candidate : candidate.substring(0, 64);
    }

    private static String shortHash(String value) {
        return String.format("%08x", value.hashCode());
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
        UUID documentMetadataId = entity.getDocumentMetadata() != null
                ? entity.getDocumentMetadata().getId()
                : null;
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
                entity.getSourceRef(),
                documentMetadataId,
                entity.getUpdatedAt()
        );
    }

    private void triggerChunkReindex(String chunkKey) {
        chunkRepository.flush();
        eventPublisher.publishEvent(AiKnowledgeReindexEvent.byChunkKey(chunkKey));
    }

    private void triggerChunkRemove(String chunkKey) {
        chunkRepository.flush();
        eventPublisher.publishEvent(AiKnowledgeReindexEvent.removeChunkKey(chunkKey));
    }

    private void triggerSourceReindex(String sourceRef, List<String> removedKeys) {
        chunkRepository.flush();
        eventPublisher.publishEvent(AiKnowledgeReindexEvent.bySourceRef(sourceRef, removedKeys));
    }
}
