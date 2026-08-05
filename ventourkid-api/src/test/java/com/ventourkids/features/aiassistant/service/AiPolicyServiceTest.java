package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.management.admin.entity.SystemPolicy;
import com.ventourkids.management.admin.repository.SystemPolicyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link AiPolicyService} — đọc policy chatbot AI từ SystemPolicy (có default).
 */
@ExtendWith(MockitoExtension.class)
class AiPolicyServiceTest {

    @Mock
    private SystemPolicyRepository systemPolicyRepository;

    private AiPolicyService service;

    @BeforeEach
    void setUp() {
        service = new AiPolicyService(systemPolicyRepository);
    }

    private void policy(String code, String value) {
        SystemPolicy p = new SystemPolicy();
        p.setValueText(value);
        when(systemPolicyRepository.findByCode(code)).thenReturn(Optional.of(p));
    }

    private void absent(String code) {
        when(systemPolicyRepository.findByCode(code)).thenReturn(Optional.empty());
    }

    @Test
    void isChatbotEnabled_defaultsTrueWhenAbsent() {
        absent("AI_CHATBOT_ENABLED");
        assertThat(service.isChatbotEnabled()).isTrue();
    }

    @Test
    void isChatbotEnabled_falseWhenPolicyFalse() {
        policy("AI_CHATBOT_ENABLED", "false");
        assertThat(service.isChatbotEnabled()).isFalse();
    }

    @Test
    void responseLanguage_defaultsViWhenAbsent() {
        absent("AI_RESPONSE_LANGUAGE");
        assertThat(service.responseLanguage()).isEqualTo("vi");
    }

    @Test
    void responseLanguage_returnsTrimmedValue() {
        policy("AI_RESPONSE_LANGUAGE", "  en  ");
        assertThat(service.responseLanguage()).isEqualTo("en");
    }

    @Test
    void dataToolsEnabled_defaultsFalseWhenAbsent() {
        absent("AI_DATA_TOOLS_ENABLED");
        assertThat(service.dataToolsEnabled()).isFalse();
    }

    @Test
    void roleBasedContext_policyTrue_alwaysOn() {
        policy("AI_ROLE_BASED_CONTEXT", "true");
        AiQueryClientContext guest = AiQueryClientContext.anonymous("1.1.1.1");
        assertThat(service.roleBasedContextEnabled(guest)).isTrue();
    }

    @Test
    void roleBasedContext_policyOff_authenticatedNonGuest_on() {
        absent("AI_ROLE_BASED_CONTEXT");
        AiQueryClientContext parent = new AiQueryClientContext(
                "1.1.1.1", UUID.randomUUID(), AiChatAudience.PARENT, "PARENT");
        assertThat(service.roleBasedContextEnabled(parent)).isTrue();
    }

    @Test
    void roleBasedContext_policyOff_guest_off() {
        absent("AI_ROLE_BASED_CONTEXT");
        assertThat(service.roleBasedContextEnabled(AiQueryClientContext.anonymous("1.1.1.1"))).isFalse();
    }
}
