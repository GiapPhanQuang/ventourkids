package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateConsentRequest(
        @NotBlank String action,
        @NotBlank String reason
) {
}
