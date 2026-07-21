package com.ventourkids.features.identity.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.RegistrationRevisionSession;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Redis-backed revision sessions ({@code redis.repositories.enabled=false}, so this is a
 * concrete bean using {@link StringRedisTemplate} instead of Spring Data Redis CrudRepository).
 */
@Repository
public class RegistrationRevisionSessionRepository {

    private static final String KEY_PREFIX = "auth:revision-session:";
    private static final String BY_REQUEST_PREFIX = "auth:revision-session:by-request:";
    private static final String BY_PHONE_PREFIX = "auth:revision-session:by-phone:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RegistrationRevisionSessionRepository(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public Optional<RegistrationRevisionSession> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        return read(KEY_PREFIX + id);
    }

    public Optional<RegistrationRevisionSession> findByPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return Optional.empty();
        }
        String id = redisTemplate.opsForValue().get(BY_PHONE_PREFIX + phone);
        return id == null ? Optional.empty() : findById(UUID.fromString(id));
    }

    public Optional<RegistrationRevisionSession> findByRequestId(UUID requestId) {
        if (requestId == null) {
            return Optional.empty();
        }
        String id = redisTemplate.opsForValue().get(BY_REQUEST_PREFIX + requestId);
        return id == null ? Optional.empty() : findById(UUID.fromString(id));
    }

    public RegistrationRevisionSession save(RegistrationRevisionSession session) {
        if (session.getId() == null) {
            session.setId(UUID.randomUUID());
        }
        if (session.getCreatedAt() == null) {
            session.setCreatedAt(java.time.Instant.now());
        }
        long hours = session.getTtlHours() > 0 ? session.getTtlHours() : 2L;
        Duration ttl = Duration.ofHours(hours);
        String json = writeJson(session);
        redisTemplate.opsForValue().set(KEY_PREFIX + session.getId(), json, ttl);
        if (session.getRequestId() != null) {
            redisTemplate.opsForValue().set(
                    BY_REQUEST_PREFIX + session.getRequestId(),
                    session.getId().toString(),
                    ttl);
        }
        if (session.getPhone() != null && !session.getPhone().isBlank()) {
            redisTemplate.opsForValue().set(
                    BY_PHONE_PREFIX + session.getPhone(),
                    session.getId().toString(),
                    ttl);
        }
        return session;
    }

    public void deleteById(UUID id) {
        findById(id).ifPresent(session -> {
            redisTemplate.delete(KEY_PREFIX + id);
            if (session.getRequestId() != null) {
                redisTemplate.delete(BY_REQUEST_PREFIX + session.getRequestId());
            }
            if (session.getPhone() != null) {
                redisTemplate.delete(BY_PHONE_PREFIX + session.getPhone());
            }
        });
    }

    private Optional<RegistrationRevisionSession> read(String key) {
        String json = redisTemplate.opsForValue().get(key);
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, RegistrationRevisionSession.class));
        } catch (JsonProcessingException exception) {
            throw new AppException(
                    "REV_SESSION_DESER",
                    "Unable to deserialize revision session",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private String writeJson(RegistrationRevisionSession session) {
        try {
            return objectMapper.writeValueAsString(session);
        } catch (JsonProcessingException exception) {
            throw new AppException(
                    "REV_SESSION_SER",
                    "Unable to serialize revision session",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
