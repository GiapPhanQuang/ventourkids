package com.ventourkids.management.admin.dto;

import java.time.Instant;

public record S3AdminObjectResponse(
        String key,
        String fileName,
        Long sizeBytes,
        String eTag,
        String storageClass,
        Instant lastModified
) {
}
