package com.ventourkids.security.jwt;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Service for managing JWT token blacklisting using Redis.
 */
@Service
public class JwtBlacklistService {
    /**
     * Prefix for Redis keys used to store blacklisted JWT tokens.
     */
    private static final String PREFIX = "auth:jwt:blacklist:";

    private final StringRedisTemplate redisTemplate;

    /**
     * Constructs a new JwtBlacklistService with the specified Redis template.
     *
     * @param redisTemplate the Redis template for interacting with Redis
     */
    public JwtBlacklistService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Blacklists a JWT token by storing its JTI (JWT ID) in Redis with a specified
     * time-to-live (TTL).
     *
     * @param jti        the JTI of the JWT token to be blacklisted
     * @param ttlSeconds the time-to-live in seconds for the blacklisted token
     */
    public void blacklist(String jti, long ttlSeconds) {
        if (jti == null || jti.isBlank() || ttlSeconds <= 0) {
            return;
        }
        redisTemplate.opsForValue().set(PREFIX + jti, "revoked", Duration.ofSeconds(ttlSeconds));
    }

    /**
     * Checks if a JWT token is blacklisted by looking up its JTI in Redis.
     *
     * @param jti the JTI of the JWT token to check
     * @return true if the token is blacklisted, false otherwise
     */
    public boolean isBlacklisted(String jti) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(PREFIX + jti));
    }
}
