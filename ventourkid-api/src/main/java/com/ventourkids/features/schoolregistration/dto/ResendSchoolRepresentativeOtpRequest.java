package com.ventourkids.features.schoolregistration.dto;

import java.util.UUID;

public record ResendSchoolRepresentativeOtpRequest(
        UUID requestId,
        @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Email String email
) {}
