package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.model.AiChatResponseType;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;

/**
 * Logs AI chat queries to {@link AuditLog} with domain=AI.
 * Legacy ai_chat_query_log table dropped; data is forwarded to audit_logs.
 */
@Service
@RequiredArgsConstructor
public class AiChatQueryLogService {
    private final AuditLogRepository auditLogRepository;

    @Transactional
    public void log(
            AiQueryClientContext context,
            String question,
            AiQueryResponse response,
            AiChatResponseType responseType,
            long latencyMs) {
        log(context, question, response, responseType, latencyMs, null);
    }

    @Transactional
    public void log(
            AiQueryClientContext context,
            String question,
            AiQueryResponse response,
            AiChatResponseType responseType,
            long latencyMs,
            String toolCode) {
        AuditLog log = new AuditLog();
        log.setDomain("AI");
        log.setAction("QUERY");

        if (context != null) {
            log.setActorAccountId(context.accountId());
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("question_preview", truncate(question, 200));
        payload.put("response_type", responseType.name());
        payload.put("grounded", response.grounded());
        payload.put("latency_ms", (int) Math.min(latencyMs, Integer.MAX_VALUE));
        if (context != null && StringUtils.hasText(context.clientIp())) {
            payload.put("client_ip", truncate(context.clientIp(), 64));
        }
        if (StringUtils.hasText(toolCode)) {
            payload.put("tool_code", truncate(toolCode, 64));
        }
        log.setPayload(payload);

        auditLogRepository.save(log);
    }

    private String truncate(String value, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
