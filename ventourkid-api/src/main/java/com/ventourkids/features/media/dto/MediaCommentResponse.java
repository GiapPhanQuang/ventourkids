package com.ventourkids.features.media.dto;

import java.time.Instant;
import java.util.UUID;

public record MediaCommentResponse(
        UUID id,
        UUID accountId,
        String authorName,
        String content,
        Instant createdAt
) {
}
