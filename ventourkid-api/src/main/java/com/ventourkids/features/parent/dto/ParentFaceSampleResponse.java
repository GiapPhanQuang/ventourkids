package com.ventourkids.features.parent.dto;

import java.util.UUID;

public record ParentFaceSampleResponse(
        UUID submissionId,
        UUID studentId,
        UUID profileId,
        UUID sampleId,
        String status
) {
}
