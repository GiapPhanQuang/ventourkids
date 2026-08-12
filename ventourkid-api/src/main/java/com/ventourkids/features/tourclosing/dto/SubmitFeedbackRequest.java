package com.ventourkids.features.tourclosing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Post-tour feedback entry (SchoolRep / Parent / Teacher). Stored in {@code feedbacks} JSONB array.
 * {@code actorRole} is optional — server always takes the role from JWT.
 */
public record SubmitFeedbackRequest(
        String actorRole,
        @Min(1) @Max(5) Integer rating,
        @Size(max = 2000) String comment,
        String targetType
) {
}
