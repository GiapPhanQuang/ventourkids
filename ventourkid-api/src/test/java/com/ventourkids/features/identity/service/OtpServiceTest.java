package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.config.AuthProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OtpServiceTest {
    private static final String IDENTIFIER = "parent@example.test";

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private OtpService otpService;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        otpService = new OtpService(
                redisTemplate,
                new AuthProperties(
                        new AuthProperties.Otp(300, 60, 5, 6),
                        new AuthProperties.RateLimit(60, 5, 10, 30)));
    }

    @Test
    void rejectsOtpCreationWhileResendCooldownIsActive() {
        when(redisTemplate.hasKey("auth:otp:cooldown:" + IDENTIFIER)).thenReturn(true);

        AppException exception = assertThrows(
                AppException.class,
                () -> otpService.createRegisterOtp(IDENTIFIER));

        assertEquals("AUTH_OTP_RESEND_TOO_SOON", exception.getCode());
        verify(valueOperations, never()).set(eq("auth:register:pending:" + IDENTIFIER), eq("pending"), eq(Duration.ofSeconds(300)));
    }

    @Test
    void locksAndClearsRegistrationOnFifthInvalidOtpAttempt() {
        String otpKey = "auth:otp:" + IDENTIFIER;
        String attemptKey = "auth:otp:attempt:" + IDENTIFIER;
        String pendingKey = "auth:register:pending:" + IDENTIFIER;
        when(valueOperations.get(otpKey)).thenReturn("stored-hash-that-does-not-match");
        when(valueOperations.increment(attemptKey)).thenReturn(5L);

        AppException exception = assertThrows(
                AppException.class,
                () -> otpService.verifyRegisterOtp(IDENTIFIER, "000000"));

        assertEquals("AUTH_OTP_LOCKED", exception.getCode());
        verify(redisTemplate).expire(attemptKey, Duration.ofSeconds(300));
        verify(redisTemplate).delete(otpKey);
        verify(redisTemplate).delete(attemptKey);
        verify(redisTemplate).delete(pendingKey);
    }
}
