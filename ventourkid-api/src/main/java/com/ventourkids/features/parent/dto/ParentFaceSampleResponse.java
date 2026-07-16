package com.ventourkids.features.parent.dto;

import java.util.UUID;

public record ParentFaceSampleResponse(
        UUID submissionId,
        UUID studentId,
        UUID rosterStudentId,
        UUID embeddingId,
        String status
) {
}
