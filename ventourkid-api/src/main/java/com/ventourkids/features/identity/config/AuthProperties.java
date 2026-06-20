package com.ventourkids.features.identity.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
/**
 * Configuration properties for authentication settings.
 */
@ConfigurationProperties(prefix = "auth")
public record AuthProperties(
        Otp otp,
        RateLimit rateLimit
) {
    public record Otp(
            long ttlSeconds,
            long resendCooldownSeconds,
            int maxAttempts,
            int length
    ) {
    }

    public record RateLimit(
            long windowSeconds,
            int register,
            int login,
            int refresh
    ) {
    }
}
