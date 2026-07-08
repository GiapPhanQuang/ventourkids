package com.ventourkids.features.facevector.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record FaceSearchResult(
        UUID studentId,
        UUID faceProfileId,
        UUID embeddingId,
        BigDecimal confidence,
        BigDecimal distance
) {
}
