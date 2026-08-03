package com.ventourkids.management.blog.dto;

import java.time.Instant;
import java.util.UUID;

public record BlogCommentResponse(
        UUID id,
        UUID accountId,
        String authorName,
        String content,
        Instant createdAt
) {
}
