package com.ventourkids.features.facevector.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Face enrollment request from mobile SDK.
 * <p>
 * {@code schoolIdRaw} accepts any string (UUID or school name).
 * The service resolves the actual UUID via {@code resolveRosterStudent}.
 * This avoids Jackson {@code UUID} deserialization errors when older mobile
 * clients send the school display name instead of the school UUID.
 */
public record FaceEnrollmentRequest(
        @NotNull UUID studentId,
        @JsonProperty("schoolId") String schoolIdRaw,
        UUID consentRecordId,
        @NotBlank String imageUrl,
        UUID imageId,
        UUID faceSampleId,
        String storageProvider,
        String pose,
        BigDecimal qualityScore,
        BigDecimal blurScore,
        BigDecimal brightnessScore,
        Boolean accepted,
        Instant capturedAt,
        UUID modelId,
        String modelName,
        String modelVersion,
        List<Double> embedding,
        Boolean primaryEmbedding
) {
    /** Returns the school UUID if {@code schoolIdRaw} is a valid UUID, or null otherwise. */
    public UUID schoolId() {
        if (schoolIdRaw == null || schoolIdRaw.isBlank()) return null;
        try {
            return UUID.fromString(schoolIdRaw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
