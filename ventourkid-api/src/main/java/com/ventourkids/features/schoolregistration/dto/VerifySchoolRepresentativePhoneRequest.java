package com.ventourkids.features.schoolregistration.dto;

import java.util.UUID;

public record VerifySchoolRepresentativePhoneRequest(
        UUID requestId,
        @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Email String email,
        String otpCode
) {}
