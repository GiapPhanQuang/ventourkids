package com.ventourkids.features.identity.schoolregistration.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SubmitSchoolRepresentativeRegistrationRequest(
    @NotBlank @Size(max = 150) String fullName,
    @NotBlank @Email @Size(max = 254) String email,
    @NotBlank @Pattern(regexp = "^[0-9+ ]{9,20}$") String phone,
    @NotBlank @Size(min = 8, max = 72) String password,

    @NotBlank @Size(max = 255) String schoolName,
    @NotBlank @Size(max = 500) String schoolAddressLine,
    @NotBlank @Pattern(regexp = "^[0-9+ ]{9,30}$") String schoolPhone,
    @Email @Size(max = 255) String schoolEmail,
    @Size(max = 500) String schoolWebsiteUrl,

    @NotBlank @Size(max = 150) String positionTitle,
    @Size(max = 150) String department,
    @Size(max = 1000) String reason,

    @AssertTrue Boolean agreeToTerms
) {}
