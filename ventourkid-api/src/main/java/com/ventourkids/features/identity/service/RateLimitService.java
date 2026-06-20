package com.ventourkids.features.identity.service;

import com.ventourkids.common.exception.AppException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Service for handling rate limiting operations.
 */
@Service
public class RateLimitService {
    private final StringRedisTemplate redisTemplate;

    /**
     * Constructs a RateLimitService with the specified Redis template.
     *
     * @param redisTemplate the Redis template for interacting with Redis
     */
    public RateLimitService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Checks the rate limit for the given key and throws an exception if the limit
     * is exceeded.
     *
     * @param key           the key to track the rate limit
     * @param limit         the maximum number of allowed requests
     * @param windowSeconds the time window in seconds for the rate limit
     * @throws AppException if the rate limit is exceeded
     */
    public void check(String key, int limit, long windowSeconds) {
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1) {
            redisTemplate.expire(key, Duration.ofSeconds(windowSeconds));
        }
        if (count != null && count > limit) {
            throw new AppException("AUTH_RATE_LIMITED", "Too many requests", HttpStatus.TOO_MANY_REQUESTS);
        }
    }
}
