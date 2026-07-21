package com.ventourkids.management.blog.dto;

import com.ventourkids.management.blog.entity.BlogMediaType;
import com.ventourkids.management.blog.entity.BlogMediaUsage;

import java.util.UUID;

public record BlogMediaUploadResponse(
        UUID id,
        String url,
        String originalFilename,
        String mimeType,
        long sizeBytes,
        BlogMediaType mediaType,
        BlogMediaUsage usage
) {
}
