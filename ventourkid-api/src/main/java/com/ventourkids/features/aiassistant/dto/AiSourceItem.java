package com.ventourkids.features.aiassistant.dto;

/**
 * A reference to a knowledge base chunk used to ground an AI answer.
 */
public record AiSourceItem(
        String section,
        String question
) {
}
