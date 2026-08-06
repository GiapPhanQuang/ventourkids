package com.ventourkids.features.retention.service;

import com.ventourkids.features.retention.entity.RetentionCategory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Computes MEDIA retention countdown for parent UX (Phase 2).
 */
@Service
public class MediaRetentionStatusService {

    private final RetentionPolicyResolver policyResolver;

    public MediaRetentionStatusService(RetentionPolicyResolver policyResolver) {
        this.policyResolver = policyResolver;
    }

    public Map<String, Object> describe(Instant completedAt, ZoneId zone) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (completedAt == null) {
            return result;
        }
        ZoneId tz = zone == null ? ZoneId.systemDefault() : zone;
        Instant expiresAt = policyResolver.expiresAt(RetentionCategory.MEDIA, completedAt);
        long daysRemaining = ChronoUnit.DAYS.between(LocalDate.now(tz), expiresAt.atZone(tz).toLocalDate());
        result.put("media_retention_expires_at", expiresAt.toString());
        result.put("media_retention_days_remaining", daysRemaining);
        result.put("show_media_retention_banner", daysRemaining >= 0 && daysRemaining <= 7);
        return result;
    }

    public int mediaRetentionDays() {
        long days = policyResolver.resolve(RetentionCategory.MEDIA).duration().toDays();
        return days > 0 ? (int) days : 30;
    }
}
