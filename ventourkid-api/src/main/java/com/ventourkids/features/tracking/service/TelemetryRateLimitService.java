package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.config.TrackingIngestionProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

@Service
public class TelemetryRateLimitService {
    private static final Logger LOGGER = LoggerFactory.getLogger(TelemetryRateLimitService.class);
    private static final DefaultRedisScript<Long> TOKEN_BUCKET_SCRIPT = new DefaultRedisScript<>("""
            local key = KEYS[1]
            local capacity = tonumber(ARGV[1])
            local refill_per_ms = tonumber(ARGV[2]) / 60000
            local clock = redis.call('TIME')
            local now = (tonumber(clock[1]) * 1000) + math.floor(tonumber(clock[2]) / 1000)
            local state = redis.call('HMGET', key, 'tokens', 'updated_at')
            local tokens = tonumber(state[1]) or capacity
            local updated_at = tonumber(state[2]) or now
            local elapsed = math.max(0, now - updated_at)
            tokens = math.min(capacity, tokens + (elapsed * refill_per_ms))
            local allowed = 0
            if tokens >= 1 then
                tokens = tokens - 1
                allowed = 1
            end
            redis.call('HSET', key, 'tokens', tokens, 'updated_at', now)
            redis.call('PEXPIRE', key, math.ceil((capacity / refill_per_ms) * 2))
            return allowed
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final TrackingIngestionProperties properties;

    public TelemetryRateLimitService(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            TrackingIngestionProperties properties) {
        this.redisTemplate = redisTemplateProvider.getIfAvailable();
        this.properties = properties;
    }

    public void checkLive(String deviceCode, String ipAddress) {
        checkTokenBucket(
                "device:live:" + safe(deviceCode),
                properties.getLiveRequestsPerMinute(),
                properties.getLiveBurst());
        if (ipAddress != null && !ipAddress.isBlank()) {
            check("ip:" + safe(ipAddress), properties.getIpRequestsPerMinute());
        }
    }

    public void checkBatch(String deviceCode, String ipAddress) {
        check("device:batch:" + safe(deviceCode), properties.getBatchRequestsPerMinute());
        if (ipAddress != null && !ipAddress.isBlank()) {
            check("ip:" + safe(ipAddress), properties.getIpRequestsPerMinute());
        }
    }

    private void checkTokenBucket(String keySuffix, int refillPerMinute, int capacity) {
        if (redisTemplate == null) {
            return;
        }
        if (refillPerMinute <= 0 || capacity <= 0) {
            throw new IllegalStateException("Telemetry live rate limit must be greater than zero");
        }
        try {
            Long allowed = redisTemplate.execute(
                    TOKEN_BUCKET_SCRIPT,
                    List.of("tracking:rate:" + keySuffix),
                    Integer.toString(capacity),
                    Integer.toString(refillPerMinute));
            if (!Long.valueOf(1L).equals(allowed)) {
                throw rateLimited();
            }
        } catch (AppException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            LOGGER.warn("Telemetry rate limiter unavailable; allowing request: {}", exception.getClass().getSimpleName());
        }
    }

    private void check(String keySuffix, int limit) {
        if (redisTemplate == null) {
            return;
        }
        String key = "tracking:rate:" + keySuffix;
        try {
            Long value = redisTemplate.opsForValue().increment(key);
            if (value != null && value == 1L) {
                redisTemplate.expire(key, Duration.ofMinutes(1));
            }
            if (value != null && value > limit) {
                throw rateLimited();
            }
        } catch (AppException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            LOGGER.warn("Telemetry rate limiter unavailable; allowing request: {}", exception.getClass().getSimpleName());
        }
    }

    private AppException rateLimited() {
        return new AppException(
                TrackingErrorCodes.TELEMETRY_RATE_LIMITED,
                "Telemetry rate limit exceeded",
                HttpStatus.TOO_MANY_REQUESTS);
    }

    private String safe(String value) {
        return value == null ? "unknown" : value.replaceAll("[^A-Za-z0-9_.:-]", "_");
    }
}
