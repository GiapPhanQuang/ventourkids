package com.ventourkids.features.aiassistant.dto;

import java.util.UUID;

public record AiConversationResponse(
        UUID id,
        String sessionId
) {
}
