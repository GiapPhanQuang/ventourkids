package com.ventourkids.features.identity.dto;

/**
 * Represents a logout request containing the refresh token to be invalidated.
 *
 * @param refreshToken the refresh token to be invalidated during logout
 */
public record LogoutRequest(
                String refreshToken) {
}
