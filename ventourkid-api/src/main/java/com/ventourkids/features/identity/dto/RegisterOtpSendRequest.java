package com.ventourkids.features.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Represents a request to send an OTP (One-Time Password) for user
 * registration,
 * containing the user's phone number and an optional role.
 *
 * @param phoneNumber the user's phone number to which the OTP will be sent
 * @param role        an optional role associated with the registration request
 */
public record RegisterOtpSendRequest(
        @NotBlank(message = "{validation.email.required}")
        @Email(message = "{validation.email.invalid}")
        @Size(max = 254, message = "{validation.email.max}")
        String email,

        @Schema(hidden = true)
        String role
) {
}
