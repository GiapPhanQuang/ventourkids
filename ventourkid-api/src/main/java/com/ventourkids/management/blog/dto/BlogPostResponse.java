package com.ventourkids.management.blog.dto;

import com.ventourkids.management.blog.entity.BlogPostCategory;
import com.ventourkids.management.blog.entity.BlogPostStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record BlogPostResponse(
        UUID id,
        String slug,
        String title,
        String excerpt,
        String content,
        String coverImageUrl,
        String authorName,
        BlogPostCategory category,
        BlogPostStatus status,
        Instant publishedAt,
        Instant createdAt,
        Instant updatedAt,
        BlogInteractionResponse interactions,
        List<Map<String, Object>> media
) {
}
