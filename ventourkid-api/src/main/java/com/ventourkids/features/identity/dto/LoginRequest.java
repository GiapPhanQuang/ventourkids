package com.ventourkids.features.identity.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "{validation.phone.required}")
        String phoneNumber,

        @NotBlank(message = "{validation.password.required}")
        String password,

        String deviceId
) {
}
