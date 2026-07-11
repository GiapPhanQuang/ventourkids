package com.ventourkids.features.parent.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public record ParentFaceSampleRequest(
        @NotBlank String imageUrl,
        Instant capturedAt
) {
}
