package com.ventourkids.features.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record RegisterOtpSendRequest(
        @NotBlank(message = "{validation.phone.required}")
        String phoneNumber,

        @Schema(hidden = true)
        String role
) {
}
