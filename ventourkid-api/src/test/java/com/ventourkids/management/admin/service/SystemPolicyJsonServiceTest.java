package com.ventourkids.management.admin.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.dto.AiChatbotConfigJson;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SystemPolicyJsonServiceTest {

    @Mock
    private SystemPolicyRepository systemPolicyRepository;

    private SystemPolicyJsonService service;

    @BeforeEach
    void setUp() {
        service = new SystemPolicyJsonService(systemPolicyRepository, new ObjectMapper());
    }

    @Test
    void readAs_deserializesChatbotConfigJson() {
        SystemPolicy policy = new SystemPolicy();
        policy.setCode("CHATBOT");
        policy.setValueJsonb(new ObjectMapper().createObjectNode()
                .put("welcome_message", "Xin chào")
                .put("disclaimer", "Disclaimer")
                .put("fallback_message", "Fallback")
                .put("system_prompt", "Prompt")
                .put("suggested_questions", "Q1\nQ2"));
        when(systemPolicyRepository.findByCode("CHATBOT")).thenReturn(Optional.of(policy));

        Optional<AiChatbotConfigJson> config = service.readAs("CHATBOT", AiChatbotConfigJson.class);

        assertThat(config).isPresent();
        assertThat(config.get().welcomeMessage()).isEqualTo("Xin chào");
        assertThat(config.get().suggestedQuestions()).isEqualTo("Q1\nQ2");
    }

    @Test
    void writeJson_persistsValueJsonb() {
        when(systemPolicyRepository.findByCode("CHATBOT")).thenReturn(Optional.empty());
        when(systemPolicyRepository.save(any(SystemPolicy.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AiChatbotConfigJson json = new AiChatbotConfigJson(
                "Welcome", "Disclaimer", "Fallback", "Prompt", "Q1");
        JsonNode node = json.toJsonNode(new ObjectMapper());
        UUID actorId = UUID.randomUUID();

        service.writeJson("AI_CONFIG", "CHATBOT", "AI Chatbot Config", "Welcome", node, actorId);

        ArgumentCaptor<SystemPolicy> captor = ArgumentCaptor.forClass(SystemPolicy.class);
        verify(systemPolicyRepository).save(captor.capture());
        SystemPolicy saved = captor.getValue();
        assertThat(saved.getCategory()).isEqualTo("AI_CONFIG");
        assertThat(saved.getCode()).isEqualTo("CHATBOT");
        assertThat(saved.getValueJsonb().get("welcome_message").asText()).isEqualTo("Welcome");
        assertThat(saved.getUpdatedBy()).isEqualTo(actorId);
    }
}
