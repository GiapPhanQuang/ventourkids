package com.ventourkids.features.aiassistant.dto;

import java.util.List;
import java.util.UUID;

public record AiConversationDetailResponse(
        UUID id,
        String sessionId,
        List<AiMessageResponse> messages
) {
}
