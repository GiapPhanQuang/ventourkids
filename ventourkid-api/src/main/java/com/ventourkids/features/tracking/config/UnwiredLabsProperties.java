package com.ventourkids.features.tracking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ventourkids.tracking.lbs.unwired-labs")
public record UnwiredLabsProperties(boolean enabled, String token, String baseUrl, Integer timeoutSeconds) {
    public int resolvedTimeoutSeconds() { return timeoutSeconds == null || timeoutSeconds <= 0 ? 10 : timeoutSeconds; }
}
