package com.ventourkids.features.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Represents a request to send an OTP (One-Time Password) for user
 * registration,
 * containing the email address or phone number chosen by the user.
 *
 * @param identifier  the email address or phone number to which the OTP is sent
 * @param role        an optional role associated with the registration request
 */
public record RegisterOtpSendRequest(
                @NotBlank(message = "{validation.email.required}") @Email(message = "{validation.email.invalid}") String identifier,

                @Schema(hidden = true) String role) {
}
