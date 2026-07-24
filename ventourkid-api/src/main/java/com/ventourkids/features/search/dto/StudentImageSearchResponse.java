package com.ventourkids.features.search.dto;

import java.util.List;
import java.util.UUID;

public record StudentImageSearchResponse(
        long total,
        List<StudentImageHit> hits
) {
    public record StudentImageHit(
            UUID studentId,
            String fullName,
            String grade,
            String faceEnrollmentStatus,
            String primaryFaceImageUrl,
            UUID schoolId,
            UUID classId,
            UUID tourId,
            Double score
    ) {
    }
}
