package com.ventourkids.features.facevector.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record FaceSearchResult(
        UUID studentId,
        UUID rosterStudentId,
        UUID embeddingId,
        UUID imageId,
        UUID faceSampleId,
        BigDecimal confidence,
        BigDecimal distance
) {
}
