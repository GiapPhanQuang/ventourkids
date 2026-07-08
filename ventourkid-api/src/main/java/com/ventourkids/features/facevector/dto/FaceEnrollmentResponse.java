package com.ventourkids.features.facevector.dto;

import java.util.UUID;

public record FaceEnrollmentResponse(
        UUID profileId,
        UUID sampleId,
        UUID embeddingId,
        UUID studentId,
        UUID schoolId,
        String profileStatus,
        boolean sampleAccepted,
        int embeddingDimension
) {
}
