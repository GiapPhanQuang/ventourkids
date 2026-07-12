package com.ventourkids.features.aiassistant.dto;

import java.util.List;

public record AiChatbotPublicConfigResponse(
        boolean enabled,
        String welcomeMessage,
        String disclaimer,
        List<String> suggestedQuestions,
        String audienceLabel
) {
}
