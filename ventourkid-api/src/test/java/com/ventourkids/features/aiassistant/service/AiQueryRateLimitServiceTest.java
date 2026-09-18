package com.ventourkids.features.aiassistant.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.aiassistant.model.AiChatAudience;
import com.ventourkids.features.aiassistant.model.AiQueryClientContext;
import com.ventourkids.features.identity.service.RateLimitService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AiQueryRateLimitServiceTest {
    private final RateLimitService rateLimitService = mock(RateLimitService.class);
    private final AiQueryRateLimitService service = new AiQueryRateLimitService(
            rateLimitService,
            new AiProperties(
                    null,
                    null,
                    null,
                    new AiProperties.RateLimit(10, 60),
                    null
            )
    );

    @Test
    void check_allowsAiQueryWhenRedisIsUnavailable() {
        doThrow(new RedisConnectionFailureException("Redis unavailable"))
                .when(rateLimitService)
                .check("ai_query_ip:127.0.0.1", 10, 60);

        assertDoesNotThrow(() -> service.check(AiQueryClientContext.anonymous("127.0.0.1")));
    }

    @Test
    void check_preservesRateLimitRejection() {
        AppException rateLimited = new AppException("AUTH_RATE_LIMITED", "Too many requests", HttpStatus.TOO_MANY_REQUESTS);
        doThrow(rateLimited)
                .when(rateLimitService)
                .check("ai_query_ip:127.0.0.1", 10, 60);

        assertThrows(AppException.class, () -> service.check(AiQueryClientContext.anonymous("127.0.0.1")));
    }

    @Test
    void check_usesAccountKeyWhenContextHasAccountId() {
        java.util.UUID accountId = java.util.UUID.randomUUID();

        service.check(new AiQueryClientContext("127.0.0.1", accountId, AiChatAudience.PARENT, "PARENT"));

        verify(rateLimitService).check("ai_query_account:" + accountId, 10, 60);
    }
}
