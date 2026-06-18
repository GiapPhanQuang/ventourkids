package com.ventourkids.features.identity.dto;

import jakarta.validation.constraints.NotBlank;

public record RefreshTokenRequest(
        @NotBlank(message = "{validation.refreshToken.required}")
        String refreshToken
) {
}
