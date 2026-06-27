package com.ventourkids.features.identity.schoolregistration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record RequestRegistrationRevisionOtpRequest(
    @NotBlank @Pattern(regexp = "^[0-9+ ]{9,20}$") String phone
) {}
