package com.ventourkids.features.aiassistant.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AiChatbotConfigResponse(
        UUID id,
        String welcomeMessage,
        String disclaimer,
        String fallbackMessage,
        String systemPrompt,
        List<String> suggestedQuestions,
        Instant updatedAt
) {
}
