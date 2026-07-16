package com.ventourkids.features.identity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
                @NotBlank(message = "{validation.email.required}") @Email(message = "{validation.email.invalid}") @Size(max = 254, message = "{validation.email.max}") String email,

                @NotBlank(message = "{validation.otp.required}") @Pattern(regexp = "\\d{6}", message = "{validation.otp.format}") String otpCode,

                @NotBlank(message = "{validation.password.required}") String newPassword,

                @NotBlank(message = "{validation.password.required}") String confirmPassword) {
}
