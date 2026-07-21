package com.ventourkids.features.aiassistant.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.entity.AiKnowledgeDocument;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Adapter — {@code ai_knowledge_document} table dropped.
 * Document metadata is stored in {@code system_policies} with category=AI_DOCUMENT
 * and code {@code AI_DOC:<uuid>}; file contents remain on disk / in knowledge chunks.
 */
@Repository
@RequiredArgsConstructor
public class AiKnowledgeDocumentRepository {

    private static final String CATEGORY = "AI_DOCUMENT";
    private static final String CODE_PREFIX = "AI_DOC:";

    private final SystemPolicyRepository systemPolicyRepository;
    private final ObjectMapper objectMapper;

    public List<AiKnowledgeDocument> findAllByActiveTrueOrderByCreatedAtDesc() {
        return systemPolicyRepository.findByCategoryOrderByCode(CATEGORY).stream()
                .map(this::toDocument)
                .filter(AiKnowledgeDocument::isActive)
                .sorted(Comparator.comparing(AiKnowledgeDocument::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public Optional<AiKnowledgeDocument> findById(UUID id) {
        return systemPolicyRepository.findByCode(codeFor(id))
                .map(this::toDocument);
    }

    public AiKnowledgeDocument save(AiKnowledgeDocument document) {
        if (document.getId() == null) {
            document.setId(UUID.randomUUID());
        }
        Instant now = Instant.now();
        if (document.getCreatedAt() == null) {
            document.setCreatedAt(now);
        }
        document.setUpdatedAt(now);

        SystemPolicy policy = systemPolicyRepository.findByCode(codeFor(document.getId()))
                .orElseGet(() -> {
                    SystemPolicy created = new SystemPolicy();
                    created.setId(document.getId());
                    created.setCode(codeFor(document.getId()));
                    created.setCategory(CATEGORY);
                    created.setName(document.getOriginalFileName() != null
                            ? document.getOriginalFileName()
                            : "Knowledge document");
                    created.setValueText(document.getStoragePath() != null ? document.getStoragePath() : "");
                    return created;
                });

        policy.setName(document.getOriginalFileName() != null
                ? document.getOriginalFileName()
                : policy.getName());
        policy.setValueText(document.getStoragePath() != null ? document.getStoragePath() : "");
        policy.setUpdatedBy(document.getUploadedBy());

        Map<String, Object> jsonb = new HashMap<>();
        jsonb.put("originalFileName", document.getOriginalFileName());
        jsonb.put("storagePath", document.getStoragePath());
        jsonb.put("active", document.isActive());
        jsonb.put("uploadedBy", document.getUploadedBy() != null ? document.getUploadedBy().toString() : null);
        jsonb.put("createdAt", document.getCreatedAt() != null ? document.getCreatedAt().toString() : now.toString());
        jsonb.put("updatedAt", document.getUpdatedAt().toString());
        policy.setValueJsonb(objectMapper.valueToTree(jsonb));

        SystemPolicy saved = systemPolicyRepository.save(policy);
        return toDocument(saved);
    }

    private AiKnowledgeDocument toDocument(SystemPolicy policy) {
        AiKnowledgeDocument document = new AiKnowledgeDocument();
        UUID id = parseIdFromCode(policy.getCode()).orElse(policy.getId());
        document.setId(id);

        Map<String, Object> jsonb = Map.of();
        if (policy.getValueJsonb() != null && policy.getValueJsonb().isObject()) {
            jsonb = objectMapper.convertValue(policy.getValueJsonb(), new TypeReference<>() {});
        }
        document.setOriginalFileName(stringVal(jsonb.get("originalFileName"), policy.getName()));
        document.setStoragePath(stringVal(jsonb.get("storagePath"), policy.getValueText()));
        document.setActive(!(jsonb.get("active") instanceof Boolean b) || b);
        document.setUploadedBy(parseUuid(jsonb.get("uploadedBy")).orElse(policy.getUpdatedBy()));
        document.setCreatedAt(parseInstant(jsonb.get("createdAt")).orElse(policy.getUpdatedAt()));
        document.setUpdatedAt(parseInstant(jsonb.get("updatedAt")).orElse(policy.getUpdatedAt()));
        return document;
    }

    private static String codeFor(UUID id) {
        return CODE_PREFIX + id;
    }

    private static Optional<UUID> parseIdFromCode(String code) {
        if (code == null || !code.startsWith(CODE_PREFIX)) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(code.substring(CODE_PREFIX.length())));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static Optional<UUID> parseUuid(Object value) {
        if (value instanceof UUID uuid) {
            return Optional.of(uuid);
        }
        if (value instanceof String s && !s.isBlank()) {
            try {
                return Optional.of(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private static Optional<Instant> parseInstant(Object value) {
        if (value instanceof Instant instant) {
            return Optional.of(instant);
        }
        if (value instanceof String s && !s.isBlank()) {
            try {
                return Optional.of(Instant.parse(s));
            } catch (Exception ignored) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private static String stringVal(Object value, String fallback) {
        if (value instanceof String s && !s.isBlank()) {
            return s;
        }
        return fallback;
    }
}
