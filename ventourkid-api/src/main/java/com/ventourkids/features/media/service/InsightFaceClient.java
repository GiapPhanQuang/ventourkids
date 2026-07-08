package com.ventourkids.features.media.service;

import com.ventourkids.features.media.dto.InsightFaceRecognitionResponse;

import java.util.UUID;

public interface InsightFaceClient {
    InsightFaceRecognitionResponse recognize(byte[] imageBytes, String filename, UUID tourId);
}
