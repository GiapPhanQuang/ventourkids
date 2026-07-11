package com.ventourkids.features.aiassistant.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateAiChatbotConfigRequest(
        @NotBlank String welcomeMessage,
        @NotBlank String disclaimer,
        @NotBlank String fallbackMessage,
        @NotBlank String suggestedQuestions,
        @NotBlank String systemPrompt
) {
}
