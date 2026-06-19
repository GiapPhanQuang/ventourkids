package com.ventourkids.features.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "{validation.phone.required}")
        String phoneNumber,

        @NotBlank(message = "{validation.fullName.required}")
        @Size(max = 120, message = "{validation.fullName.max}")
        String fullName,

        @Email(message = "{validation.email.invalid}")
        @Size(max = 254, message = "{validation.email.max}")
        String email,

        @NotBlank(message = "{validation.password.required}")
        String password,

        @NotBlank(message = "{validation.otp.required}")
        String otpCode,

        @Schema(hidden = true)
        String role
) {
}
