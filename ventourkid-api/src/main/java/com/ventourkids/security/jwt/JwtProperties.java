package com.ventourkids.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;
/**
 * Configuration properties for JWT (JSON Web Token) settings.
 */
@ConfigurationProperties(prefix = "security.jwt")
public record JwtProperties(
        String accessSecret,
        String refreshSecret,
        long accessTtlSeconds,
        long refreshTtlSeconds
) {
}
