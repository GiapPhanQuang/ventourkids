package com.ktbms.iam.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Authentication session response (UC-AUTH-01/02/refresh). ADR-001: access + refresh token pair. */
public record AuthResponse(
    UUID userId,
    String accessToken,
    String refreshToken,
    Instant accessTokenExpiresAt,
    List<String> roles,
    String status
) {}
