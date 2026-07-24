package com.ventourkids.features.media.dto;

import java.util.List;

public record InsightFaceEmbeddingResponse(
        List<DetectedFace> faces
) {
    public List<DetectedFace> safeFaces() {
        return faces == null ? List.of() : faces;
    }

    public record DetectedFace(
            String boundingBox,
            String providerFaceId,
            List<Double> embedding
    ) {
    }
}
