package com.ventourkids.features.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "{validation.phone.required}")
        String phoneNumber,

        @NotBlank(message = "{validation.fullName.required}")
        @Size(max = 120, message = "{validation.fullName.max}")
        String fullName,

        @NotBlank(message = "{validation.email.required}")
        @Email(message = "{validation.email.invalid}")
        @Size(max = 254, message = "{validation.email.max}")
        String email,

        @NotBlank(message = "{validation.password.required}")
        String password,

        @NotBlank(message = "{validation.otp.required}")
        @Pattern(regexp = "\\d{6}", message = "{validation.otp.format}")
        String otpCode,

        @AssertTrue(message = "{validation.terms.accepted}")
        boolean termsAccepted,

        @Schema(hidden = true)
        String role
) {
}
