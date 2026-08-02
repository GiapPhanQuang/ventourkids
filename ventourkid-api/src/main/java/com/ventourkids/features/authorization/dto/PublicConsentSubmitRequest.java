package com.ventourkids.features.authorization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.Map;

public record PublicConsentSubmitRequest(
        @NotBlank @Pattern(regexp = "\\d{6}") String otpCode,
        @NotNull Map<String, Boolean> scopes) {}
