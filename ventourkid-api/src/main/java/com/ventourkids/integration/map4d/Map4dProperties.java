package com.ventourkids.integration.map4d;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "map4d")
public record Map4dProperties(
        String apiKey,
        String baseUrl,
        String autosuggestPath,
        String detailPath,
        Integer defaultSize,
        Integer timeoutSeconds) {

    private static final String DEFAULT_BASE_URL = "https://api.map4d.vn/sdk";
    private static final String DEFAULT_AUTOSUGGEST_PATH = "autosuggest";
    private static final String DEFAULT_DETAIL_PATH = "place/detail/{id}";
    private static final String DEFAULT_ROUTE_PATH = "route";
    private static final int DEFAULT_SIZE = 5;
    private static final int DEFAULT_TIMEOUT_SECONDS = 10;

    public String resolvedBaseUrl() {
        String normalized = baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl;
        return normalized.replaceAll("/+$", "");
    }

    public String resolvedAutosuggestPath() {
        return normalizePath(autosuggestPath, DEFAULT_AUTOSUGGEST_PATH);
    }

    public String resolvedDetailPath() {
        return normalizePath(detailPath, DEFAULT_DETAIL_PATH);
    }

    public String resolvedRoutePath() {
        return normalizePath(null, DEFAULT_ROUTE_PATH);
    }

    public int resolvedDefaultSize() {
        return defaultSize == null || defaultSize <= 0 ? DEFAULT_SIZE : defaultSize;
    }

    public int resolvedTimeoutSeconds() {
        return timeoutSeconds == null || timeoutSeconds <= 0 ? DEFAULT_TIMEOUT_SECONDS : timeoutSeconds;
    }

    private String normalizePath(String value, String fallback) {
        String path = value == null || value.isBlank() ? fallback : value;
        return path.startsWith("/") ? path : "/" + path;
    }
}
