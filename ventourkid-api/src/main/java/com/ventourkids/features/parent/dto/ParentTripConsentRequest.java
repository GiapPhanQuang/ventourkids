package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;

/** Parent-only, purpose-by-purpose consent submission. */
public record ParentTripConsentRequest(
        @NotNull UUID operationPlanId,
        @NotBlank String noticeVersion,
        @NotBlank String otpCode,
        @NotNull Map<String, Boolean> scopes) {}
