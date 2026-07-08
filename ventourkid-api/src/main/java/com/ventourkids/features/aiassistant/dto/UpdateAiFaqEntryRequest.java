package com.ventourkids.features.aiassistant.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateAiFaqEntryRequest(
        @NotBlank String question,
        @NotBlank String answer,
        boolean enabled,
        int sortOrder
) {
}
