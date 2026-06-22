package com.ventourkids.features.identity.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Represents a login request containing the user's identifier, password, and
 * optional device ID.
 *
 * @param identifier the user's login identifier (e.g., email or phone number)
 * @param password   the user's password
 * @param deviceId   an optional device ID for tracking the device used for
 *                   login
 */
public record LoginRequest(
        @NotBlank(message = "{validation.loginIdentifier.required}")
        String identifier,

                @NotBlank(message = "{validation.password.required}") String password,

                String deviceId) {
}
