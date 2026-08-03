package com.ventourkids.features.tourclosing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Post-tour feedback entry (SchoolRep / Parent). Stored in {@code feedbacks} JSONB array.
 */
public record SubmitFeedbackRequest(
        @NotBlank String actorRole,
        @Min(1) @Max(5) Integer rating,
        @Size(max = 2000) String comment,
        String targetType
) {
}
