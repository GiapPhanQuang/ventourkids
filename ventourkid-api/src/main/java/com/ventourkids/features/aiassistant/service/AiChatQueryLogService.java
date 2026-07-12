package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.dto.AiQueryResponse;
import com.ventourkids.features.aiassistant.entity.AiChatQueryLog;
import com.ventourkids.features.aiassistant.model.AiChatResponseType;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.aiassistant.repository.AiChatQueryLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class AiChatQueryLogService {
    private final AiChatQueryLogRepository repository;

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
        AiChatQueryLog log = new AiChatQueryLog();
        if (context != null) {
            log.setAccountId(context.accountId());
            log.setClientIp(truncate(context.clientIp(), 64));
        }
        log.setQuestionPreview(truncate(question, 200));
        log.setResponseType(responseType.name());
        log.setGrounded(response.grounded());
        log.setLatencyMs((int) Math.min(latencyMs, Integer.MAX_VALUE));
        if (StringUtils.hasText(toolCode)) {
            log.setToolCode(truncate(toolCode, 64));
        }
        repository.save(log);
    }

    private String truncate(String value, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
