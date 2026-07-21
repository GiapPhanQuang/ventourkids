package com.ventourkids.features.aiassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.config.AiConstants;
import com.ventourkids.features.aiassistant.dto.AiChatbotConfigResponse;
import com.ventourkids.features.aiassistant.dto.UpdateAiChatbotConfigRequest;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.service.SystemPolicyJsonService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatbotConfigServiceTest {

    @Mock
    private SystemPolicyJsonService systemPolicyJsonService;

    @Mock
    private AiPolicyService aiPolicyService;

    @Mock
    private AiChatRoleService chatRoleService;

    private AiChatbotConfigService service;

    @BeforeEach
    void setUp() {
        service = new AiChatbotConfigService(
                systemPolicyJsonService,
                new ObjectMapper(),
                aiPolicyService,
                chatRoleService
        );
    }

    @Test
    void getAdminConfig_readsFromSystemPolicyJson() {
        SystemPolicy policy = chatbotPolicy(
                "Xin chào",
                "Disclaimer",
                "Fallback",
                "Prompt",
                "Q1\nQ2"
        );
        when(systemPolicyJsonService.findByCategoryAndCode("AI_CONFIG", "CHATBOT"))
                .thenReturn(Optional.of(policy));

        AiChatbotConfigResponse response = service.getAdminConfig();

        assertThat(response.welcomeMessage()).isEqualTo("Xin chào");
        assertThat(response.suggestedQuestions()).containsExactly("Q1", "Q2");
        assertThat(response.systemPrompt()).isEqualTo("Prompt");
    }

    @Test
    void getFallbackMessage_usesDefaultWhenMissing() {
        SystemPolicy policy = chatbotPolicy("", "", "", "", "");
        when(systemPolicyJsonService.findByCategoryAndCode("AI_CONFIG", "CHATBOT"))
                .thenReturn(Optional.of(policy));

        assertThat(service.getFallbackMessage()).isEqualTo(AiConstants.FALLBACK_MESSAGE);
    }

    @Test
    void updateConfig_writesJsonToSystemPolicy() {
        when(systemPolicyJsonService.writeJson(
                eq("AI_CONFIG"),
                eq("CHATBOT"),
                eq("AI Chatbot Config"),
                eq("New welcome"),
                any(),
                any(UUID.class)
        )).thenAnswer(invocation -> {
            SystemPolicy saved = chatbotPolicy(
                    "New welcome",
                    "New disclaimer",
                    "New fallback",
                    "New prompt",
                    "Q1"
            );
            return saved;
        });

        UUID actorId = UUID.randomUUID();
        AiChatbotConfigResponse response = service.updateConfig(
                actorId,
                new UpdateAiChatbotConfigRequest(
                        "New welcome",
                        "New disclaimer",
                        "New fallback",
                        "New prompt",
                        "Q1"
                )
        );

        assertThat(response.welcomeMessage()).isEqualTo("New welcome");
        assertThat(response.fallbackMessage()).isEqualTo("New fallback");

        ArgumentCaptor<com.fasterxml.jackson.databind.JsonNode> jsonCaptor =
                ArgumentCaptor.forClass(com.fasterxml.jackson.databind.JsonNode.class);
        verify(systemPolicyJsonService).writeJson(
                eq("AI_CONFIG"),
                eq("CHATBOT"),
                eq("AI Chatbot Config"),
                eq("New welcome"),
                jsonCaptor.capture(),
                eq(actorId)
        );
        assertThat(jsonCaptor.getValue().get("welcome_message").asText()).isEqualTo("New welcome");
    }

    @Test
    void createDefaultState_whenPolicyMissing() {
        when(systemPolicyJsonService.findByCategoryAndCode("AI_CONFIG", "CHATBOT"))
                .thenReturn(Optional.empty());
        when(systemPolicyJsonService.findByCode("CHATBOT")).thenReturn(Optional.empty());
        when(systemPolicyJsonService.writeJson(
                eq("AI_CONFIG"),
                eq("CHATBOT"),
                eq("AI Chatbot Config"),
                any(),
                any(),
                isNull()
        )).thenAnswer(invocation -> {
            SystemPolicy saved = chatbotPolicy(
                    "Xin chào! Tôi là trợ lý VentourKids.",
                    "Trợ lý AI chỉ trả lời dựa trên nội dung đã được phê duyệt.",
                    AiConstants.FALLBACK_MESSAGE,
                    AiConstants.DEFAULT_SYSTEM_PROMPT,
                    "VentourKids là gì?"
            );
            return saved;
        });

        AiChatbotConfigResponse response = service.getAdminConfig();

        assertThat(response.welcomeMessage()).contains("VentourKids");
        assertThat(response.fallbackMessage()).isEqualTo(AiConstants.FALLBACK_MESSAGE);
    }

    private static SystemPolicy chatbotPolicy(
            String welcome,
            String disclaimer,
            String fallback,
            String prompt,
            String suggestions) {
        SystemPolicy policy = new SystemPolicy();
        policy.setId(UUID.fromString("40000000-0000-4000-8000-000000000001"));
        policy.setValueJsonb(new ObjectMapper().createObjectNode()
                .put("welcome_message", welcome)
                .put("disclaimer", disclaimer)
                .put("fallback_message", fallback)
                .put("system_prompt", prompt)
                .put("suggested_questions", suggestions));
        return policy;
    }
}
