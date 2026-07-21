package com.ventourkids.features.facevector.dto;

import java.util.UUID;

public record FaceEnrollmentCaptureResponse(
        UUID captureId,
        UUID documentMetadataId,
        String pose,
        String imageUrl,
        int detectedFaceCount,
        String providerFaceId,
        String boundingBox
) {
}
