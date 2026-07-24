package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiChatResponseType;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AiChatQueryLogServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    private AiChatQueryLogService service;

    @BeforeEach
    void setUp() {
        service = new AiChatQueryLogService(auditLogRepository);
    }

    @Test
    void log_persistsAuditLogWithMigratedShape() {
        UUID accountId = UUID.randomUUID();
        AiQueryClientContext context = new AiQueryClientContext(
                "127.0.0.1", accountId, AiChatAudience.PARENT, "parent");
        AiQueryResponse response = new AiQueryResponse(
                "answer",
                true,
                "disclaimer",
                List.of());

        service.log(context, "  làm sao đặt tour?  ", response, AiChatResponseType.RAG, 1234L, "school_tour_summary");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();

        assertThat(saved.getDomain()).isEqualTo(AiChatQueryLogService.DOMAIN);
        assertThat(saved.getAction()).isEqualTo(AiChatQueryLogService.ACTION);
        assertThat(saved.getTargetType()).isEqualTo(AiChatQueryLogService.TARGET_TYPE);
        assertThat(saved.getActorAccountId()).isEqualTo(accountId);
        assertThat(saved.getReason()).isEqualTo("làm sao đặt tour?");
        assertThat(saved.getPayload())
                .containsEntry("grounded", true)
                .containsEntry("latency_ms", 1234)
                .containsEntry("response_type", "RAG")
                .containsEntry("client_ip", "127.0.0.1")
                .containsEntry("tool_code", "school_tour_summary");
        assertThat(saved.getPayload()).doesNotContainKey("question_preview");
    }

    @Test
    void log_truncatesLongQuestionAndSetsNullToolCode() {
        String longQuestion = "x".repeat(250);
        AiQueryResponse response = new AiQueryResponse("ok", false, "", List.of());

        service.log(null, longQuestion, response, AiChatResponseType.FALLBACK, 99L, null);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();

        assertThat(saved.getReason()).hasSize(200);
        assertThat(saved.getActorAccountId()).isNull();
        assertThat(saved.getPayload()).containsEntry("tool_code", null);
        assertThat(saved.getPayload()).doesNotContainKey("client_ip");
    }
}
