package com.ventourkids.features.aiassistant.model;

import java.util.UUID;

public record AiQueryClientContext(
        String clientIp,
        UUID accountId,
        AiChatAudience audience,
        String roleCode
) {
    public static AiQueryClientContext anonymous(String clientIp) {
        return new AiQueryClientContext(clientIp, null, AiChatAudience.GUEST, null);
    }
}
