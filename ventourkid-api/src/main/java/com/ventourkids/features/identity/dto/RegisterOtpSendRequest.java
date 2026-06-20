package com.ventourkids.features.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * Represents a request to send an OTP (One-Time Password) for user
 * registration,
 * containing the user's phone number and an optional role.
 *
 * @param phoneNumber the user's phone number to which the OTP will be sent
 * @param role        an optional role associated with the registration request
 */
public record RegisterOtpSendRequest(
                @NotBlank(message = "{validation.phone.required}") String phoneNumber,

                @Schema(hidden = true) String role) {
}
