package com.ktbms.iam.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT configuration bound from application.yml [app.jwt.*].
 * ADR-001: short-lived access token (15 min) + long-lived refresh token (7 days).
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
    String secret,
    long accessTokenExpirationMs,
    long refreshTokenExpirationMs,
    String refreshTokenPepper
) {}
