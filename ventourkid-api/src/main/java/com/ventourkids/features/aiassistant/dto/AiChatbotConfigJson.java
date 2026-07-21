package com.ventourkids.features.aiassistant.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * JSON shape stored in {@code system_policies.value_jsonb} for code {@code CHATBOT}.
 */
public record AiChatbotConfigJson(
        @JsonProperty("welcome_message") String welcomeMessage,
        @JsonProperty("disclaimer") String disclaimer,
        @JsonProperty("fallback_message") String fallbackMessage,
        @JsonProperty("system_prompt") String systemPrompt,
        @JsonProperty("suggested_questions") String suggestedQuestions
) {
    public static AiChatbotConfigJson empty() {
        return new AiChatbotConfigJson("", "", "", "", "");
    }

    public static AiChatbotConfigJson fromJsonNode(JsonNode node, ObjectMapper objectMapper) {
        if (node == null || node.isNull() || !node.isObject()) {
            return empty();
        }
        return objectMapper.convertValue(node, AiChatbotConfigJson.class);
    }

    public JsonNode toJsonNode(ObjectMapper objectMapper) {
        return objectMapper.valueToTree(this);
    }
}
