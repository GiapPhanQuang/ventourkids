package com.ventourkids.features.facevector.dto;

import java.util.UUID;

public record FaceStatusResponse(
        UUID rosterStudentId,
        UUID studentId,
        UUID schoolId,
        String status,
        String consentScope,
        UUID consentRecordId,
        long sampleCount,
        long embeddingCount
) {
}
