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
 * Logs AI chat query metadata to {@link AuditLog} ({@code domain=AI}, {@code action=QUERY},
 * {@code target_type=AI_QUERY}). Replaces the legacy {@code ai_chat_query_log} table.
 */
@Service
@RequiredArgsConstructor
public class AiChatQueryLogService {

    static final String DOMAIN = "AI";
    static final String ACTION = "QUERY";
    static final String TARGET_TYPE = "AI_QUERY";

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
        log.setDomain(DOMAIN);
        log.setAction(ACTION);
        log.setTargetType(TARGET_TYPE);
        log.setReason(truncate(question, 200));

        if (context != null) {
            log.setActorAccountId(context.accountId());
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("grounded", response.grounded());
        payload.put("latency_ms", (int) Math.min(latencyMs, Integer.MAX_VALUE));
        payload.put("response_type", responseType.name());
        if (context != null && StringUtils.hasText(context.clientIp())) {
            payload.put("client_ip", truncate(context.clientIp(), 64));
        }
        payload.put("tool_code", StringUtils.hasText(toolCode) ? truncate(toolCode, 64) : null);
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
