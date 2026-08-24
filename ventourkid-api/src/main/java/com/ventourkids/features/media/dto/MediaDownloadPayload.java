package com.ventourkids.features.media.dto;

/**
 * Binary payload for authenticated tour-media download (avoids browser CORS on S3).
 */
public record MediaDownloadPayload(
        byte[] bytes,
        String filename,
        String contentType) {
}
