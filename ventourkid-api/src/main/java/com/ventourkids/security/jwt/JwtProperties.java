package com.ventourkids.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security.jwt")
public record JwtProperties(
        String accessSecret,
        String refreshSecret,
        long accessTtlSeconds,
        long refreshTtlSeconds
) {
}
