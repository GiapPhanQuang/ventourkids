package com.ventourkids.features.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterOtpSendRequest(
        @NotBlank(message = "{validation.phone.required}")
        String phoneNumber,

        @NotBlank(message = "{validation.fullName.required}")
        @Size(max = 120, message = "{validation.fullName.max}")
        String fullName,

        @NotBlank(message = "{validation.password.required}")
        String password,

        @Schema(hidden = true)
        String role
) {
}
