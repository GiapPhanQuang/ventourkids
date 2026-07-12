package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.config.AiConstants;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.dto.AiChatbotConfigResponse;
import com.ventourkids.features.aiassistant.dto.AiChatbotPublicConfigResponse;
import com.ventourkids.features.aiassistant.dto.UpdateAiChatbotConfigRequest;
import com.ventourkids.features.aiassistant.entity.AiChatbotConfig;
import com.ventourkids.features.aiassistant.repository.AiChatbotConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AiChatbotConfigService {
    private static final UUID DEFAULT_CONFIG_ID = UUID.fromString("40000000-0000-4000-8000-000000000001");

    private final AiChatbotConfigRepository configRepository;
    private final AiPolicyService aiPolicyService;
    private final AiChatRoleService chatRoleService;

    @Transactional(readOnly = true)
    public AiChatbotConfigResponse getAdminConfig() {
        return toResponse(getOrCreateConfig());
    }

    @Transactional(readOnly = true)
    public AiChatbotPublicConfigResponse getPublicConfig() {
        return getPublicConfig(null);
    }

    @Transactional(readOnly = true)
    public AiChatbotPublicConfigResponse getPublicConfig(AiQueryClientContext context) {
        AiChatbotConfig config = getOrCreateConfig();
        boolean roleBased = aiPolicyService.roleBasedContextEnabled(context);
        var audience = context != null ? context.audience() : com.ventourkids.features.aiassistant.model.AiChatAudience.GUEST;
        List<String> adminSuggestions = parseSuggestedQuestions(config.getSuggestedQuestions());
        return new AiChatbotPublicConfigResponse(
                aiPolicyService.isChatbotEnabled(),
                resolveWelcomeMessage(context),
                config.getDisclaimer(),
                chatRoleService.suggestedQuestions(audience, adminSuggestions, roleBased),
                roleBased ? chatRoleService.audienceLabel(audience) : null
        );
    }

    @Transactional(readOnly = true)
    public String getFallbackMessage() {
        String fallback = getOrCreateConfig().getFallbackMessage();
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
        String welcome = getOrCreateConfig().getWelcomeMessage();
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
        String prompt = getOrCreateConfig().getSystemPrompt();
        return StringUtils.hasText(prompt) ? prompt.trim() : AiConstants.DEFAULT_SYSTEM_PROMPT;
    }

    @Transactional(readOnly = true)
    public String getDisclaimer() {
        String disclaimer = getOrCreateConfig().getDisclaimer();
        return StringUtils.hasText(disclaimer) ? disclaimer.trim() : "";
    }

    @Transactional
    public AiChatbotConfigResponse updateConfig(UUID actorId, UpdateAiChatbotConfigRequest request) {
        AiChatbotConfig config = getOrCreateConfig();
        config.setWelcomeMessage(request.welcomeMessage().trim());
        config.setDisclaimer(request.disclaimer().trim());
        config.setFallbackMessage(request.fallbackMessage().trim());
        config.setSuggestedQuestions(request.suggestedQuestions().trim());
        config.setSystemPrompt(request.systemPrompt().trim());
        config.setUpdatedBy(actorId);
        return toResponse(configRepository.save(config));
    }

    private AiChatbotConfig getOrCreateConfig() {
        return configRepository.findById(DEFAULT_CONFIG_ID)
                .or(() -> configRepository.findAll().stream().findFirst())
                .orElseGet(this::createDefaultConfig);
    }

    private AiChatbotConfig createDefaultConfig() {
        AiChatbotConfig config = new AiChatbotConfig();
        config.setId(DEFAULT_CONFIG_ID);
        config.setWelcomeMessage("Xin chào! Tôi là trợ lý VentourKids. Bạn có thể hỏi về quy trình, chính sách và hướng dẫn sử dụng nền tảng.");
        config.setDisclaimer("Trợ lý AI chỉ trả lời dựa trên nội dung đã được phê duyệt. Thông tin quan trọng vui lòng xác nhận với nhà trường hoặc đội ngũ vận hành.");
        config.setFallbackMessage(AiConstants.FALLBACK_MESSAGE);
        config.setSystemPrompt(AiConstants.DEFAULT_SYSTEM_PROMPT);
        config.setSuggestedQuestions(String.join("\n", List.of(
                "VentourKids là gì?",
                "Làm sao để liên kết tài khoản con?",
                "Quy trình đăng ký tour của nhà trường như thế nào?"
        )));
        return configRepository.save(config);
    }

    private AiChatbotConfigResponse toResponse(AiChatbotConfig config) {
        return new AiChatbotConfigResponse(
                config.getId(),
                config.getWelcomeMessage(),
                config.getDisclaimer(),
                config.getFallbackMessage(),
                resolveSystemPrompt(config),
                parseSuggestedQuestions(config.getSuggestedQuestions()),
                config.getUpdatedAt()
        );
    }

    private String resolveSystemPrompt(AiChatbotConfig config) {
        return StringUtils.hasText(config.getSystemPrompt())
                ? config.getSystemPrompt().trim()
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
}
