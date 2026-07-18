package com.ventourkids.features.media.service;

import com.ventourkids.features.media.dto.InsightFaceEmbeddingResponse;
import com.ventourkids.features.media.dto.InsightFaceRecognitionResponse;

import java.util.List;
import java.util.UUID;

public interface InsightFaceClient {
    default InsightFaceEmbeddingResponse embed(byte[] imageBytes, String filename) {
        return new InsightFaceEmbeddingResponse(List.of());
    }

    default InsightFaceRecognitionResponse recognize(byte[] imageBytes, String filename, UUID tourId) {
        return recognize(imageBytes, filename, tourId, null);
    }

    InsightFaceRecognitionResponse recognize(byte[] imageBytes, String filename, UUID tourId, UUID groupId);
}
