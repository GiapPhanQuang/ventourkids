package com.ventourkids.features.identity.dto;

public record AuthRequestContext(
        String ipAddress,
        String userAgent
) {
}
