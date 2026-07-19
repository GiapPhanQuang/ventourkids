package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.RealtimeTicketResponse;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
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
import java.util.Set;
import java.util.UUID;

@Service
public class TrackingRealtimeTicketService {
    private static final Duration TICKET_TTL = Duration.ofSeconds(60);
    private static final String KEY_PREFIX = "tracking:realtime-ticket:";

    private final StringRedisTemplate redisTemplate;
    private final TrackingScopeService scopeService;
    private final ObjectMapper objectMapper;
    private final TrackerAssignmentRepository assignmentRepository;
    private final TrackingAuditPersistenceService auditService;
    private final SecureRandom secureRandom = new SecureRandom();

    public TrackingRealtimeTicketService(
            StringRedisTemplate redisTemplate,
            TrackingScopeService scopeService,
            ObjectMapper objectMapper,
            TrackerAssignmentRepository assignmentRepository,
            TrackingAuditPersistenceService auditService) {
        this.redisTemplate = redisTemplate;
        this.scopeService = scopeService;
        this.objectMapper = objectMapper;
        this.assignmentRepository = assignmentRepository;
        this.auditService = auditService;
    }

    public RealtimeTicketResponse create(Authentication authentication, UUID operationPlanId) {
        TrackingPrincipal principal = scopeService.principal(authentication)
                .filter(value -> scopeService.canViewOperationPlanLocations(authentication, operationPlanId))
                .orElseThrow(() -> denied("Tracking operation scope denied"));
        Set<UUID> visibleAssignments = scopeService.visibleAssignmentIds(authentication, operationPlanId);
        auditSelectedAssignments(principal, operationPlanId, visibleAssignments);

        byte[] random = new byte[32];
        secureRandom.nextBytes(random);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        Instant expiresAt = Instant.now().plus(TICKET_TTL);
        TicketClaims claims = new TicketClaims(
                principal.accountId(), principal.role(), operationPlanId, visibleAssignments, expiresAt);
        try {
            redisTemplate.opsForValue().set(
                    KEY_PREFIX + hash(ticket),
                    objectMapper.writeValueAsString(claims),
                    TICKET_TTL);
        } catch (Exception exception) {
            throw new AppException(TrackingErrorCodes.REALTIME_UNAVAILABLE,
                    "Realtime ticket store is unavailable", HttpStatus.SERVICE_UNAVAILABLE);
        }
        return new RealtimeTicketResponse(ticket,
                "/api/v1/tracking/stream?ticket=" + ticket, expiresAt);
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
            throw new AppException(TrackingErrorCodes.REALTIME_UNAVAILABLE,
                    "Realtime ticket store is unavailable", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private void auditSelectedAssignments(
            TrackingPrincipal principal,
            UUID operationPlanId,
            Set<UUID> visibleAssignments) {
        assignmentRepository.findAllById(visibleAssignments).stream()
                .filter(assignment -> assignment.getTargetType() == AssignmentTargetType.SELECTED_STUDENT)
                .forEach(assignment -> auditService.record(
                        principal.accountId(), principal.role(), operationPlanId,
                        AssignmentTargetType.SELECTED_STUDENT,
                        assignment.getTargetId(), assignment.getId(),
                        TrackingAuditAction.VIEW_SELECTED_STUDENT_LAST_KNOWN,
                        "REALTIME_SAFETY_MONITORING", "ALLOWED", null));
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
        return new AppException(TrackingErrorCodes.REALTIME_TICKET_INVALID,
                "Realtime ticket is invalid, expired, or already used", HttpStatus.UNAUTHORIZED);
    }

    private AppException denied(String message) {
        return new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, message, HttpStatus.FORBIDDEN);
    }

    public record TicketClaims(
            UUID accountId,
            String role,
            UUID operationPlanId,
            Set<UUID> visibleAssignmentIds,
            Instant expiresAt) {
        public TicketClaims {
            visibleAssignmentIds = visibleAssignmentIds == null ? Set.of() : Set.copyOf(visibleAssignmentIds);
        }
    }
}
