package com.ventourkids.features.schoolregistration.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Soft-onboard school representative registration — account + school + OTP only.
 * Proof document / admin approval / revision are no longer part of this flow.
 */
public record SubmitSchoolRepresentativeRegistrationRequest(
    @NotBlank @Size(max = 150) String fullName,
    @NotBlank @Email @Size(max = 254) String email,
    @NotBlank @Pattern(regexp = "^[0-9+ ]{9,20}$") String phone,
    @NotBlank @Size(min = 8, max = 72) String password,
    @NotBlank @Size(min = 8, max = 72) String confirmPassword,

    UUID existingSchoolId,
    @Size(max = 255) String schoolName,
    @Size(max = 500) String schoolAddressLine,
    /** Required when creating a new school — org contact, not the registrant's phone. */
    @Pattern(regexp = "^$|^[0-9+ ]{9,30}$") String schoolPhone,
    /** Optional org email — not auto-filled from the registrant. */
    @Email @Size(max = 255) String schoolEmail,
    @Size(max = 500) String schoolWebsiteUrl,
    Double schoolLatitude,
    Double schoolLongitude,

    /** Optional — defaults to "Người đại diện". */
    @Size(max = 150) String positionTitle,
    @Size(max = 150) String department,
    @Size(max = 1000) String reason,

    @AssertTrue Boolean agreeToTerms
) {}
