package com.ventourkids.features.facevector.dto;

import java.util.UUID;

public record FaceStatusResponse(
        UUID profileId,
        UUID studentId,
        UUID schoolId,
        String status,
        String consentScope,
        UUID consentRecordId,
        long sampleCount,
        long embeddingCount
) {
}
