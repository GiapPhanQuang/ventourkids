package com.ventourkids.features.aiassistant.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.entity.AiChatbotConfig;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Adapter bridging legacy {@link AiChatbotConfig} API to {@code system_policies}
 * with code=CHATBOT, category=AI_CONFIG, value_jsonb containing config fields.
 */
@Repository
@RequiredArgsConstructor
public class AiChatbotConfigRepository {

    private static final String CHATBOT_CODE = "CHATBOT";
    private static final String AI_CONFIG_CATEGORY = "AI_CONFIG";
    private static final UUID DEFAULT_CONFIG_ID = UUID.fromString("40000000-0000-4000-8000-000000000001");

    private final SystemPolicyRepository systemPolicyRepository;
    private final ObjectMapper objectMapper;

    public Optional<AiChatbotConfig> findById(UUID id) {
        return systemPolicyRepository.findByCode(CHATBOT_CODE)
                .map(this::toConfig);
    }

    public List<AiChatbotConfig> findAll() {
        return systemPolicyRepository.findByCode(CHATBOT_CODE)
                .map(this::toConfig)
                .map(List::of)
                .orElse(List.of());
    }

    public AiChatbotConfig save(AiChatbotConfig config) {
        SystemPolicy policy = systemPolicyRepository.findByCode(CHATBOT_CODE)
                .orElseGet(() -> {
                    SystemPolicy p = new SystemPolicy();
                    p.setCode(CHATBOT_CODE);
                    p.setCategory(AI_CONFIG_CATEGORY);
                    p.setName("AI Chatbot Config");
                    p.setValueText(config.getWelcomeMessage() != null ? config.getWelcomeMessage() : "");
                    return p;
                });

        Map<String, Object> jsonb = Map.of(
                "welcome_message", nvl(config.getWelcomeMessage()),
                "disclaimer", nvl(config.getDisclaimer()),
                "fallback_message", nvl(config.getFallbackMessage()),
                "system_prompt", nvl(config.getSystemPrompt()),
                "suggested_questions", nvl(config.getSuggestedQuestions())
        );
        policy.setValueJsonb(objectMapper.valueToTree(jsonb));
        policy.setValueText(nvl(config.getWelcomeMessage()));
        policy.setUpdatedBy(config.getUpdatedBy());
        SystemPolicy saved = systemPolicyRepository.save(policy);
        return toConfig(saved);
    }

    private AiChatbotConfig toConfig(SystemPolicy policy) {
        AiChatbotConfig config = new AiChatbotConfig();
        config.setId(policy.getId() != null ? policy.getId() : DEFAULT_CONFIG_ID);
        config.setUpdatedBy(policy.getUpdatedBy());
        config.setUpdatedAt(policy.getUpdatedAt());

        if (policy.getValueJsonb() != null && policy.getValueJsonb().isObject()) {
            Map<String, Object> jsonb = objectMapper.convertValue(policy.getValueJsonb(), new TypeReference<>() {});
            config.setWelcomeMessage((String) jsonb.get("welcome_message"));
            config.setDisclaimer((String) jsonb.get("disclaimer"));
            config.setFallbackMessage((String) jsonb.get("fallback_message"));
            config.setSystemPrompt((String) jsonb.get("system_prompt"));
            config.setSuggestedQuestions((String) jsonb.get("suggested_questions"));
        } else {
            config.setWelcomeMessage(policy.getValueText());
        }
        return config;
    }

    private String nvl(String s) {
        return s != null ? s : "";
    }
}
