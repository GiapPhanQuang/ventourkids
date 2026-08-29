package com.ventourkids.features.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Represents a registration request containing the user's personal information
 * and authentication details.
 *
 * @param identifier  the email address or phone number verified by OTP
 * @param fullName    the user's full name
 * @param email       the user's email address
 * @param password    the user's password
 * @param confirmPassword repeated password confirmation
 * @param otpCode     the OTP code for verification
 * @param termsAccepted whether the user accepted the current terms
 * @param role        an optional role associated with the registration request
 */
public record RegisterRequest(
                @NotBlank(message = "{validation.email.required}") @Email(message = "{validation.email.invalid}") String identifier,

                @NotBlank(message = "{validation.fullName.required}") @Size(max = 120, message = "{validation.fullName.max}") String fullName,

                @NotBlank(message = "{validation.password.required}") String password,

                @NotBlank(message = "{validation.password.required}") String confirmPassword,

                @NotBlank(message = "{validation.otp.required}") @Pattern(regexp = "\\d{6}", message = "{validation.otp.format}") String otpCode,

                @AssertTrue(message = "{validation.terms.accepted}") boolean termsAccepted,

                @Schema(hidden = true) String role) {
}
