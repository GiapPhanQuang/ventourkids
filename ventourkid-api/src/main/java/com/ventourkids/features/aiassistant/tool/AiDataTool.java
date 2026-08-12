package com.ventourkids.features.aiassistant.tool;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;

import java.util.Set;

/**
 * Fixed backend data tool — returns structured facts for LLM paraphrase (no free SQL).
 */
public interface AiDataTool {
    String code();

    Set<AiChatAudience> supportedAudiences();

    default boolean isAllowed(AiQueryClientContext context) {
        if (context == null) {
            return supportedAudiences().contains(AiChatAudience.GUEST);
        }
        if (requiresAuthentication() && context.accountId() == null) {
            return false;
        }
        return supportedAudiences().contains(context.audience());
    }

    default boolean requiresAuthentication() {
        return !supportedAudiences().contains(AiChatAudience.GUEST);
    }

    boolean matches(String question);

    AiDataToolResult execute(String question, AiQueryClientContext context);
}
