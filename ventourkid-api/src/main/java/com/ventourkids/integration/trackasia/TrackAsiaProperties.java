package com.ventourkids.integration.trackasia;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "trackasia")
public record TrackAsiaProperties(
        String apiKey,
        String baseUrl,
        Integer defaultSize,
        Integer timeoutSeconds) {

    private static final String DEFAULT_BASE_URL = "https://maps.track-asia.com/api/v2/place";
    private static final int DEFAULT_SIZE = 5;
    private static final int DEFAULT_TIMEOUT_SECONDS = 10;

    public String resolvedBaseUrl() {
        if (baseUrl == null || baseUrl.isBlank()) {
            return DEFAULT_BASE_URL;
        }
        return baseUrl.replaceAll("/+$", "");
    }

    public int resolvedDefaultSize() {
        return defaultSize == null || defaultSize <= 0 ? DEFAULT_SIZE : defaultSize;
    }

    public int resolvedTimeoutSeconds() {
        return timeoutSeconds == null || timeoutSeconds <= 0 ? DEFAULT_TIMEOUT_SECONDS : timeoutSeconds;
    }
}
