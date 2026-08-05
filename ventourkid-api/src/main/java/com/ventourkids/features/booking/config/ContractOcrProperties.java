package com.ventourkids.features.booking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

@ConfigurationProperties(prefix = "booking.contract.ocr")
public record ContractOcrProperties(
        String engine,
        String baseUrl,
        String dockerBaseUrl,
        String fallbackBaseUrls,
        String apiKey,
        int timeoutSeconds,
        int maxPages,
        int minTextChars,
        float renderDpi
) {
    public boolean isOff() {
        return !StringUtils.hasText(engine) || "off".equalsIgnoreCase(engine.trim());
    }

    public boolean isVietOcr() {
        return StringUtils.hasText(engine) && "vietocr".equalsIgnoreCase(engine.trim());
    }
}
