package com.ventourkids.features.facevector.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FaceEnrollmentRequest(
        @NotNull UUID studentId,
        @NotNull UUID schoolId,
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
}
