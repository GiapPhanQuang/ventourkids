package com.ventourkids.features.identity.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Represents a request to refresh an access token using a valid refresh token.
 *
 * @param refreshToken the refresh token used to obtain a new access token
 */
public record RefreshTokenRequest(
                @NotBlank(message = "{validation.refreshToken.required}") String refreshToken) {
}
