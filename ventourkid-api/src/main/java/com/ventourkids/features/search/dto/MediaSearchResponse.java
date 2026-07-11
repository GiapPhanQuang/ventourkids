package com.ventourkids.features.search.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MediaSearchResponse(
        long total,
        List<MediaHit> hits
) {
    public record MediaHit(
            UUID mediaId,
            String fileUrl,
            String thumbnailUrl,
            List<String> taggedStudentNames,
            String moderationStatus,
            Instant takenAt,
            Double score
    ) {
    }
}
