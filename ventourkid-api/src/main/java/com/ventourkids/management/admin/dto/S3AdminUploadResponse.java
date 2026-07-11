package com.ventourkids.management.admin.dto;

public record S3AdminUploadResponse(
        String bucketName,
        String key,
        String fileName,
        Long sizeBytes,
        String eTag
) {
}
