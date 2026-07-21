package com.ventourkids.features.aiassistant.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * AI Chatbot configuration POJO — table {@code ai_chatbot_config} dropped.
 * Config is now stored in {@code system_policies} with code=CHATBOT, category=AI_CONFIG,
 * value_jsonb containing all fields. Stub retained for service compatibility.
 */
public class AiChatbotConfig {
    private UUID id;
    private String welcomeMessage;
    private String disclaimer;
    private String fallbackMessage;
    private String suggestedQuestions;
    private String systemPrompt;
    private UUID updatedBy;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = Instant.now();

    public AiChatbotConfig() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getWelcomeMessage() { return welcomeMessage; }
    public void setWelcomeMessage(String welcomeMessage) { this.welcomeMessage = welcomeMessage; }

    public String getDisclaimer() { return disclaimer; }
    public void setDisclaimer(String disclaimer) { this.disclaimer = disclaimer; }

    public String getFallbackMessage() { return fallbackMessage; }
    public void setFallbackMessage(String fallbackMessage) { this.fallbackMessage = fallbackMessage; }

    public String getSuggestedQuestions() { return suggestedQuestions; }
    public void setSuggestedQuestions(String suggestedQuestions) { this.suggestedQuestions = suggestedQuestions; }

    public String getSystemPrompt() { return systemPrompt; }
    public void setSystemPrompt(String systemPrompt) { this.systemPrompt = systemPrompt; }

    public UUID getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(UUID updatedBy) { this.updatedBy = updatedBy; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
