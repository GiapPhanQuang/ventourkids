package com.ventourkids.features.identity.schoolregistration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyRegistrationRevisionOtpRequest(
    @NotBlank String phone,
    @NotBlank @Size(min = 6, max = 6) String otpCode
) {}
