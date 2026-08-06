package com.ventourkids.features.retention.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.retention.entity.RetentionCategory;
import com.ventourkids.management.admin.entity.ExpirationAction;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Reads RETENTION rows from {@code system_policies} with safe defaults (BF-04 / BR-68).
 */
@Component
public class RetentionPolicyResolver {

    public record RetentionWindow(Duration duration, ExpirationAction action) {
    }

    private static final Map<RetentionCategory, RetentionWindow> DEFAULTS = Map.of(
            RetentionCategory.FACE_ENROLLMENT,
            new RetentionWindow(Duration.ofHours(24), ExpirationAction.HARD_DELETE),
            RetentionCategory.MEDIA,
            new RetentionWindow(Duration.ofDays(30), ExpirationAction.HARD_DELETE),
            RetentionCategory.LOCATION_TELEMETRY,
            new RetentionWindow(Duration.ofDays(30), ExpirationAction.HARD_DELETE),
            RetentionCategory.LIVESTREAM_RECORDINGS,
            new RetentionWindow(Duration.ofDays(30), ExpirationAction.HARD_DELETE),
            RetentionCategory.TOUR_HISTORY,
            new RetentionWindow(Duration.ofDays(1825), ExpirationAction.ARCHIVE),
            RetentionCategory.INCIDENT_RECORDS,
            new RetentionWindow(Duration.ofDays(1095), ExpirationAction.ARCHIVE));

    private final SystemPolicyRepository systemPolicyRepository;
    private final ObjectMapper objectMapper;

    public RetentionPolicyResolver(SystemPolicyRepository systemPolicyRepository, ObjectMapper objectMapper) {
        this.systemPolicyRepository = systemPolicyRepository;
        this.objectMapper = objectMapper;
    }

    public RetentionWindow resolve(RetentionCategory category) {
        RetentionWindow fallback = DEFAULTS.get(category);
        Optional<SystemPolicy> policy = systemPolicyRepository.findByCode(category.name());
        if (policy.isEmpty()) {
            return fallback;
        }
        Map<String, Object> value = asMap(policy.get());
        ExpirationAction action = parseAction(value.get("expirationAction"), fallback.action());
        Duration duration = parseDuration(value, category, fallback.duration());
        return new RetentionWindow(duration, action);
    }

    public Instant expiresAt(RetentionCategory category, Instant completedAt) {
        Instant base = completedAt == null ? Instant.now() : completedAt;
        return base.plus(resolve(category).duration());
    }

    private Duration parseDuration(Map<String, Object> value, RetentionCategory category, Duration fallback) {
        if (category == RetentionCategory.FACE_ENROLLMENT) {
            Object graceHours = value.get("graceHours");
            if (graceHours instanceof Number n && n.intValue() > 0) {
                return Duration.ofHours(n.intValue());
            }
        }
        Object retentionDays = value.get("retentionDays");
        if (retentionDays instanceof Number n && n.intValue() > 0) {
            if (category == RetentionCategory.FACE_ENROLLMENT && n.intValue() == 1) {
                return Duration.ofHours(24);
            }
            return Duration.ofDays(n.intValue());
        }
        return fallback;
    }

    private ExpirationAction parseAction(Object raw, ExpirationAction fallback) {
        if (raw instanceof String s) {
            try {
                return ExpirationAction.valueOf(s);
            } catch (IllegalArgumentException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private Map<String, Object> asMap(SystemPolicy policy) {
        if (policy.getValueJsonb() == null || !policy.getValueJsonb().isObject()) {
            return Map.of();
        }
        return objectMapper.convertValue(policy.getValueJsonb(), new TypeReference<>() {});
    }
}
