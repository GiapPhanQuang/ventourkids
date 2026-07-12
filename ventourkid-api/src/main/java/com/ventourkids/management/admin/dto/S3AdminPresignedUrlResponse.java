package com.ventourkids.management.admin.dto;

import java.time.Instant;

public record S3AdminPresignedUrlResponse(
        String key,
        String url,
        Instant expiresAt
) {
}
