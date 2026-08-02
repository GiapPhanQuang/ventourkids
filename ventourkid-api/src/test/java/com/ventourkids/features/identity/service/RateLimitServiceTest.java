package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link RateLimitService} — mã TC: RL (xem KTBMS-IAM-TDD-001 §S4).
 */
class RateLimitServiceTest {

    private static final String KEY = "auth:rl:submit:+84900000000";
    private static final int LIMIT = 5;
    private static final long WINDOW = 60L;

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private RateLimitService rateLimitService;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        rateLimitService = new RateLimitService(redisTemplate);
    }

    @Test
        // RL-TC-001 / RL-TC-004 — lần đầu: dưới limit + đặt TTL = windowSeconds
    void allowsFirstRequestAndSetsTtl() {
        when(valueOperations.increment(KEY)).thenReturn(1L);

        assertDoesNotThrow(() -> rateLimitService.check(KEY, LIMIT, WINDOW));

        verify(redisTemplate).expire(eq(KEY), eq(Duration.ofSeconds(WINDOW)));
    }

    @Test
        // RL-TC-002 (biên) — count == limit vẫn qua, không đặt lại TTL
    void allowsAtLimitBoundaryWithoutResettingTtl() {
        when(valueOperations.increment(KEY)).thenReturn((long) LIMIT);

        assertDoesNotThrow(() -> rateLimitService.check(KEY, LIMIT, WINDOW));

        verify(redisTemplate, never()).expire(eq(KEY), org.mockito.ArgumentMatchers.any());
    }

    @Test
        // RL-TC-003 — vượt limit → AUTH_RATE_LIMITED (429)
    void throwsWhenOverLimit() {
        when(valueOperations.increment(KEY)).thenReturn((long) (LIMIT + 1));

        AppException ex = assertThrows(AppException.class,
                () -> rateLimitService.check(KEY, LIMIT, WINDOW));

        assertEquals("AUTH_RATE_LIMITED", ex.getCode());
        assertEquals(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
    }

    @Test
        // Phòng thủ: increment trả null (Redis lỗi) → không ném, không expire
    void doesNothingWhenIncrementReturnsNull() {
        when(valueOperations.increment(KEY)).thenReturn(null);

        assertDoesNotThrow(() -> rateLimitService.check(KEY, LIMIT, WINDOW));

        verify(redisTemplate, never()).expire(eq(KEY), org.mockito.ArgumentMatchers.any());
    }
}
