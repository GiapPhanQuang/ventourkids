package com.ventourkids.integration.openai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * JSON models for OpenAI Chat Completions API.
 */
final class OpenAiChatModels {
    private OpenAiChatModels() {
    }

    record ChatCompletionRequest(
            String model,
            List<ChatMessage> messages,
            Double temperature
    ) {
    }

    record ChatMessage(
            String role,
            String content
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatCompletionResponse(
            List<ChatChoice> choices
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatChoice(
            ChatMessage message,
            @JsonProperty("finish_reason") String finishReason
    ) {
    }
}
