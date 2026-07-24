package com.ventourkids.features.identity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetOtpSendRequest(
                @NotBlank(message = "{validation.email.required}") @Email(message = "{validation.email.invalid}") @Size(max = 254, message = "{validation.email.max}") String email) {
}
