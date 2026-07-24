package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrackingContractDto.RealtimeTicketResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrackingRealtimeTicketService {
    private static final Duration TICKET_TTL = Duration.ofSeconds(60);
    private static final String KEY_PREFIX = "tracking:realtime-ticket:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final SecureRandom secureRandom = new SecureRandom();

    public RealtimeTicketResponse create(Authentication authentication, UUID operationPlanId) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AppException("LOCATION_SCOPE_DENIED", "Authentication required", HttpStatus.UNAUTHORIZED);
        }
        if (operationPlanId == null) {
            throw new AppException("TELEMETRY_VALIDATION_FAILED", "operationPlanId is required", HttpStatus.BAD_REQUEST);
        }

        UUID accountId = UUID.fromString(authentication.getName());
        String role = authentication.getAuthorities().stream()
                .findFirst()
                .map(Object::toString)
                .orElse("UNKNOWN");

        byte[] random = new byte[32];
        secureRandom.nextBytes(random);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        Instant expiresAt = Instant.now().plus(TICKET_TTL);
        TicketClaims claims = new TicketClaims(accountId, role, operationPlanId, expiresAt);
        try {
            redisTemplate.opsForValue().set(
                    KEY_PREFIX + hash(ticket),
                    objectMapper.writeValueAsString(claims),
                    TICKET_TTL);
        } catch (Exception exception) {
            throw new AppException("REALTIME_UNAVAILABLE", "Realtime ticket store is unavailable",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
        return RealtimeTicketResponse.builder()
                .ticket(ticket)
                .streamUrl("/api/v1/tracking/stream?ticket=" + ticket)
                .expiresAt(expiresAt)
                .build();
    }

    public TicketClaims consume(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            throw invalidTicket();
        }
        try {
            String value = redisTemplate.opsForValue().getAndDelete(KEY_PREFIX + hash(ticket));
            if (value == null) {
                throw invalidTicket();
            }
            TicketClaims claims = objectMapper.readValue(value, TicketClaims.class);
            if (claims.expiresAt() == null || !claims.expiresAt().isAfter(Instant.now())) {
                throw invalidTicket();
            }
            return claims;
        } catch (AppException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new AppException("REALTIME_UNAVAILABLE", "Realtime ticket store is unavailable",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private String hash(String ticket) {
        try {
            return java.util.HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(ticket.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private AppException invalidTicket() {
        return new AppException("REALTIME_TICKET_INVALID",
                "Realtime ticket is invalid, expired, or already used", HttpStatus.UNAUTHORIZED);
    }

    public record TicketClaims(UUID accountId, String role, UUID operationPlanId, Instant expiresAt) {}
}
