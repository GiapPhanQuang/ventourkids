package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Reads runtime AI chatbot policies managed from Admin System Policies.
 */
@Service
@RequiredArgsConstructor
public class AiPolicyService {
    private static final String CODE_CHATBOT_ENABLED = "AI_CHATBOT_ENABLED";
    private static final String CODE_RESPONSE_LANGUAGE = "AI_RESPONSE_LANGUAGE";
    private static final String CODE_SHOW_SOURCE_REFERENCE = "AI_SHOW_SOURCE_REFERENCE";
    private static final String CODE_ROLE_BASED_CONTEXT = "AI_ROLE_BASED_CONTEXT";
    private static final String CODE_DATA_TOOLS_ENABLED = "AI_DATA_TOOLS_ENABLED";

    private final SystemPolicyRepository systemPolicyRepository;

    public boolean isChatbotEnabled() {
        return getBooleanPolicy(CODE_CHATBOT_ENABLED, true);
    }

    public boolean showSourceReference() {
        return getBooleanPolicy(CODE_SHOW_SOURCE_REFERENCE, false);
    }

    public boolean roleBasedContextEnabled() {
        return getBooleanPolicy(CODE_ROLE_BASED_CONTEXT, false);
    }

    /**
     * Role-aware mode is on when admin policy enables it, or when the caller is an authenticated
     * non-guest user (so logged-in school reps/parents still get role context if policy was not migrated).
     */
    public boolean roleBasedContextEnabled(AiQueryClientContext context) {
        if (roleBasedContextEnabled()) {
            return true;
        }
        return context != null
                && context.accountId() != null
                && context.audience() != null
                && context.audience() != com.ventourkids.features.aiassistant.model.AiChatAudience.GUEST;
    }

    public String responseLanguage() {
        String value = getPolicyValue(CODE_RESPONSE_LANGUAGE);
        return StringUtils.hasText(value) ? value.trim() : "vi";
    }

    public boolean dataToolsEnabled() {
        return getBooleanPolicy(CODE_DATA_TOOLS_ENABLED, false);
    }

    private boolean getBooleanPolicy(String code, boolean defaultValue) {
        String value = getPolicyValue(code);
        if (!StringUtils.hasText(value)) {
            return defaultValue;
        }
        return Boolean.parseBoolean(value.trim());
    }

    private String getPolicyValue(String code) {
        return systemPolicyRepository.findByCode(code)
                .map(policy -> policy.getValueText())
                .orElse(null);
    }
}
