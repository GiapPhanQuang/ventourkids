package com.ventourkids.features.identity.dto;

import jakarta.validation.constraints.NotBlank;

public record GoogleLoginRequest(
        @NotBlank(message = "VALIDATION_FAILED") String googleToken,
        @NotBlank(message = "VALIDATION_FAILED") String deviceId) {
}
