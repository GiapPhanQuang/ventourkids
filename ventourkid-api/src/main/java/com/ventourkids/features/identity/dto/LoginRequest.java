package com.ventourkids.features.identity.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "{validation.loginIdentifier.required}")
        String identifier,

        @NotBlank(message = "{validation.password.required}")
        String password,

        String deviceId
) {
}
