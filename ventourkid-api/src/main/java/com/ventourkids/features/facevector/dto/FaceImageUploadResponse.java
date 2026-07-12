package com.ventourkids.features.facevector.dto;

import java.util.List;
import java.util.UUID;

public record FaceImageUploadResponse(
        UUID documentMetadataId,
        String imageUrl,
        String storageProvider,
        String originalFilename,
        String mimeType,
        long sizeBytes,
        String checksumSha256,
        int detectedFaceCount,
        List<Double> embedding,
        String providerFaceId,
        String boundingBox
) {
}
