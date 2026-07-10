package com.ventourkids.features.aiassistant.dto;

import jakarta.validation.constraints.Size;

public record CreateAiConversationRequest(
        @Size(max = 64) String sessionId
) {
}
