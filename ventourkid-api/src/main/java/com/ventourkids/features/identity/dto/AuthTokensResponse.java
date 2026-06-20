package com.ventourkids.features.identity.dto;

/**
 * Represents the response containing authentication tokens.
 *
 * @param accessToken  the access token issued to the client
 * @param refreshToken the refresh token issued to the client
 * @param tokenType    the type of token (e.g., "Bearer")
 * @param expiresIn    the duration in seconds until the access token expires
 */
public record AuthTokensResponse(
                String accessToken,
                String refreshToken,
                String tokenType,
                long expiresIn) {
}
