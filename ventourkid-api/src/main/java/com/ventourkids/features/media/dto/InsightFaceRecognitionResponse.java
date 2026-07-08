package com.ventourkids.features.media.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record InsightFaceRecognitionResponse(
        List<DetectedFace> faces
) {
    public List<DetectedFace> safeFaces() {
        return faces == null ? List.of() : faces;
    }

    public record DetectedFace(
            UUID studentId,
            String studentDisplayName,
            BigDecimal confidence,
            String boundingBox,
            String providerFaceId
    ) {
    }
}
