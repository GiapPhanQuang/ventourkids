package com.ventourkids.features.aiassistant.service;

import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.identity.service.RateLimitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiQueryRateLimitService {
    private final RateLimitService rateLimitService;
    private final AiProperties aiProperties;

    public void check(AiQueryClientContext context) {
        String key = buildKey(context);
        AiProperties.RateLimit rateLimit = aiProperties.rateLimit();
        try {
            rateLimitService.check(key, rateLimit.limit(), rateLimit.windowSeconds());
        } catch (RedisConnectionFailureException ex) {
            log.warn("AI query rate limit skipped because Redis is unavailable: {}", ex.getMessage());
        }
    }

    private String buildKey(AiQueryClientContext context) {
        if (context.accountId() != null) {
            return "ai_query_account:" + context.accountId();
        }
        String clientIp = StringUtils.hasText(context.clientIp()) ? context.clientIp().trim() : "unknown";
        return "ai_query_ip:" + clientIp;
    }
}
