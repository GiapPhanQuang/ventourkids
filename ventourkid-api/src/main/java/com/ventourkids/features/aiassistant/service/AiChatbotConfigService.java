package com.ventourkids.features.aiassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.aiassistant.config.AiConstants;
import com.ventourkids.features.aiassistant.dto.AiChatbotConfigJson;
import com.ventourkids.features.aiassistant.dto.AiChatbotConfigResponse;
import com.ventourkids.features.aiassistant.dto.AiChatbotPublicConfigResponse;
import com.ventourkids.features.aiassistant.dto.UpdateAiChatbotConfigRequest;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.service.SystemPolicyJsonService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AiChatbotConfigService {
    static final String CHATBOT_CODE = "CHATBOT";
    static final String AI_CONFIG_CATEGORY = "AI_CONFIG";
    private static final UUID DEFAULT_CONFIG_ID = UUID.fromString("40000000-0000-4000-8000-000000000001");

    private final SystemPolicyJsonService systemPolicyJsonService;
    private final ObjectMapper objectMapper;
    private final AiPolicyService aiPolicyService;
    private final AiChatRoleService chatRoleService;

    @Transactional(readOnly = true)
    public AiChatbotConfigResponse getAdminConfig() {
        return toResponse(getOrCreateState());
    }

    @Transactional(readOnly = true)
    public AiChatbotPublicConfigResponse getPublicConfig() {
        return getPublicConfig(null);
    }

    @Transactional(readOnly = true)
    public AiChatbotPublicConfigResponse getPublicConfig(AiQueryClientContext context) {
        AiChatbotConfigState state = getOrCreateState();
        boolean roleBased = aiPolicyService.roleBasedContextEnabled(context);
        var audience = context != null
                ? context.audience()
                : com.ventourkids.features.aiassistant.model.AiChatAudience.GUEST;
        List<String> adminSuggestions = parseSuggestedQuestions(state.config().suggestedQuestions());
        return new AiChatbotPublicConfigResponse(
                aiPolicyService.isChatbotEnabled(),
                resolveWelcomeMessage(context),
                state.config().disclaimer(),
                chatRoleService.suggestedQuestions(audience, adminSuggestions, roleBased),
                roleBased ? chatRoleService.audienceLabel(audience) : null
        );
    }

    @Transactional(readOnly = true)
    public String getFallbackMessage() {
        String fallback = getOrCreateState().config().fallbackMessage();
        return StringUtils.hasText(fallback) ? fallback.trim() : AiConstants.FALLBACK_MESSAGE;
    }

    @Transactional(readOnly = true)
    public String getWelcomeMessage() {
        return getWelcomeMessage(null);
    }

    @Transactional(readOnly = true)
    public String getWelcomeMessage(AiQueryClientContext context) {
        return resolveWelcomeMessage(context);
    }

    private String resolveWelcomeMessage(AiQueryClientContext context) {
        String welcome = getOrCreateState().config().welcomeMessage();
        String base = StringUtils.hasText(welcome) ? welcome.trim() : "Xin chào! Tôi là trợ lý VentourKids.";
        if (context == null) {
            return base;
        }
        return chatRoleService.resolveWelcomeMessage(
                base,
                context.audience(),
                aiPolicyService.roleBasedContextEnabled(context)
        );
    }

    @Transactional(readOnly = true)
    public String getSystemPrompt() {
        String prompt = getOrCreateState().config().systemPrompt();
        return StringUtils.hasText(prompt) ? prompt.trim() : AiConstants.DEFAULT_SYSTEM_PROMPT;
    }

    @Transactional(readOnly = true)
    public String getDisclaimer() {
        String disclaimer = getOrCreateState().config().disclaimer();
        return StringUtils.hasText(disclaimer) ? disclaimer.trim() : "";
    }

    @Transactional
    public AiChatbotConfigResponse updateConfig(UUID actorId, UpdateAiChatbotConfigRequest request) {
        AiChatbotConfigJson config = new AiChatbotConfigJson(
                request.welcomeMessage().trim(),
                request.disclaimer().trim(),
                request.fallbackMessage().trim(),
                request.systemPrompt().trim(),
                request.suggestedQuestions().trim()
        );
        SystemPolicy saved = systemPolicyJsonService.writeJson(
                AI_CONFIG_CATEGORY,
                CHATBOT_CODE,
                "AI Chatbot Config",
                config.welcomeMessage(),
                config.toJsonNode(objectMapper),
                actorId
        );
        return toResponse(toState(saved));
    }

    private AiChatbotConfigState getOrCreateState() {
        return systemPolicyJsonService.findByCategoryAndCode(AI_CONFIG_CATEGORY, CHATBOT_CODE)
                .map(this::toState)
                .or(() -> systemPolicyJsonService.findByCode(CHATBOT_CODE).map(this::toState))
                .orElseGet(this::createDefaultState);
    }

    private AiChatbotConfigState createDefaultState() {
        AiChatbotConfigJson config = defaultConfigJson();
        SystemPolicy saved = systemPolicyJsonService.writeJson(
                AI_CONFIG_CATEGORY,
                CHATBOT_CODE,
                "AI Chatbot Config",
                config.welcomeMessage(),
                config.toJsonNode(objectMapper),
                null
        );
        if (saved.getId() == null) {
            saved.setId(DEFAULT_CONFIG_ID);
        }
        return toState(saved);
    }

    private AiChatbotConfigJson defaultConfigJson() {
        return new AiChatbotConfigJson(
                "Xin chào! Tôi là trợ lý VentourKids. Bạn có thể hỏi về quy trình, chính sách và hướng dẫn sử dụng nền tảng.",
                "Trợ lý AI chỉ trả lời dựa trên nội dung đã được phê duyệt. Thông tin quan trọng vui lòng xác nhận với nhà trường hoặc đội ngũ vận hành.",
                AiConstants.FALLBACK_MESSAGE,
                AiConstants.DEFAULT_SYSTEM_PROMPT,
                String.join("\n", List.of(
                        "VentourKids là gì?",
                        "Làm sao để liên kết tài khoản con?",
                        "Quy trình đăng ký tour của nhà trường như thế nào?"
                ))
        );
    }

    private AiChatbotConfigState toState(SystemPolicy policy) {
        AiChatbotConfigJson config = AiChatbotConfigJson.fromJsonNode(policy.getValueJsonb(), objectMapper);
        if (!hasAnyConfigField(config) && StringUtils.hasText(policy.getValueText())) {
            config = new AiChatbotConfigJson(
                    policy.getValueText(),
                    config.disclaimer(),
                    config.fallbackMessage(),
                    config.systemPrompt(),
                    config.suggestedQuestions()
            );
        }
        UUID id = policy.getId() != null ? policy.getId() : DEFAULT_CONFIG_ID;
        Instant updatedAt = policy.getUpdatedAt() != null ? policy.getUpdatedAt() : Instant.now();
        return new AiChatbotConfigState(id, config, updatedAt);
    }

    private boolean hasAnyConfigField(AiChatbotConfigJson config) {
        return StringUtils.hasText(config.welcomeMessage())
                || StringUtils.hasText(config.disclaimer())
                || StringUtils.hasText(config.fallbackMessage())
                || StringUtils.hasText(config.systemPrompt())
                || StringUtils.hasText(config.suggestedQuestions());
    }

    private AiChatbotConfigResponse toResponse(AiChatbotConfigState state) {
        return new AiChatbotConfigResponse(
                state.id(),
                state.config().welcomeMessage(),
                state.config().disclaimer(),
                state.config().fallbackMessage(),
                resolveSystemPrompt(state.config()),
                parseSuggestedQuestions(state.config().suggestedQuestions()),
                state.updatedAt()
        );
    }

    private String resolveSystemPrompt(AiChatbotConfigJson config) {
        return StringUtils.hasText(config.systemPrompt())
                ? config.systemPrompt().trim()
                : AiConstants.DEFAULT_SYSTEM_PROMPT;
    }

    List<String> parseSuggestedQuestions(String raw) {
        if (!StringUtils.hasText(raw)) {
            return List.of();
        }
        return Arrays.stream(raw.split("\\R"))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .toList();
    }

    private record AiChatbotConfigState(UUID id, AiChatbotConfigJson config, Instant updatedAt) {
    }
}
