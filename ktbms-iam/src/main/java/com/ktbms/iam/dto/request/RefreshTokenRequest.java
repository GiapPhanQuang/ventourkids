package com.ktbms.iam.dto.request;

import jakarta.validation.constraints.NotBlank;

/** Refresh token request — only the raw refresh token is passed. */
public record RefreshTokenRequest(@NotBlank String refreshToken, String deviceInfo) {}
