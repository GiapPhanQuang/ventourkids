package com.ventourkids.features.facevector.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record OfflineFaceTemplateResponse(
        UUID rosterStudentId,
        UUID embeddingId,
        String modelName,
        String modelVersion,
        BigDecimal qualityScore,
        List<Double> embedding
) {
}
