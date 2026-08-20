package com.ventourkids.features.facevector.dto;

import java.util.List;
import java.util.UUID;

public record MultiAngleFaceEnrollmentResponse(
        UUID rosterStudentId,
        UUID studentId,
        UUID schoolId,
        UUID enrollmentBatchId,
        UUID embeddingId,
        UUID mobileEmbeddingId,
        UUID primaryImageId,
        UUID primaryFaceSampleId,
        String enrollmentStatus,
        int capturedImageCount,
        int embeddingDimension,
        List<FaceEnrollmentCaptureResponse> captures
) {
}
