package com.ventourkids.security.jwt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link JwtBlacklistService} — quản lý danh sách JTI bị thu hồi trên Redis.
 */
@ExtendWith(MockitoExtension.class)
class JwtBlacklistServiceTest {

    private static final String PREFIX = "auth:jwt:blacklist:";

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;

    private JwtBlacklistService service;

    @BeforeEach
    void setUp() {
        service = new JwtBlacklistService(redisTemplate);
    }

    @Test
    void blacklist_storesJtiWithTtl() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        service.blacklist("jti-1", 900);

        verify(valueOps).set(PREFIX + "jti-1", "revoked", Duration.ofSeconds(900));
    }

    @Test
    void blacklist_ignoresNullBlankOrNonPositiveTtl() {
        service.blacklist(null, 900);
        service.blacklist("   ", 900);
        service.blacklist("jti-1", 0);
        service.blacklist("jti-1", -5);

        verifyNoInteractions(redisTemplate);
    }

    @Test
    void isBlacklisted_trueWhenKeyExists() {
        when(redisTemplate.hasKey(PREFIX + "jti-1")).thenReturn(true);

        assertThat(service.isBlacklisted("jti-1")).isTrue();
    }

    @Test
    void isBlacklisted_falseWhenAbsentOrNull() {
        when(redisTemplate.hasKey(PREFIX + "absent")).thenReturn(false);
        when(redisTemplate.hasKey(PREFIX + "nullish")).thenReturn(null);

        assertThat(service.isBlacklisted("absent")).isFalse();
        assertThat(service.isBlacklisted("nullish")).isFalse();
    }
}
