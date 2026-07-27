package com.ventourkids.features.facevector.dto;

import java.util.UUID;

public record FaceEnrollmentResponse(
        UUID rosterStudentId,
        UUID embeddingId,
        UUID imageId,
        UUID faceSampleId,
        UUID studentId,
        UUID schoolId,
        String enrollmentStatus,
        boolean sampleAccepted,
        int embeddingDimension
) {
}
