package com.ventourkids.features.aiassistant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for the AI query endpoint.
 *
 * @param question the user's question
 */
public record AiQueryRequest(
        @NotBlank(message = "{validation.ai.question.required}")
        @Size(max = 500, message = "{validation.ai.question.max}")
        String question
) {
}
