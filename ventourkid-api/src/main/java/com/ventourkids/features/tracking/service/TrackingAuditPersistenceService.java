package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrackingAuditEventDto;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.entity.TrackingAuditEvent;
import com.ventourkids.features.tracking.repository.TrackingAuditEventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

@Service
@Transactional(propagation = Propagation.REQUIRES_NEW)
public class TrackingAuditPersistenceService {
    private final TrackingAuditEventRepository repository;

    public TrackingAuditPersistenceService(TrackingAuditEventRepository repository) {
        this.repository = repository;
    }

    public TrackingAuditEventDto record(UUID actorAccountId, String actorRole, UUID operationPlanId,
                                        AssignmentTargetType targetType, UUID targetId, UUID assignmentId,
                                        TrackingAuditAction action, String reason, String result, String requestId) {
        return persist(actorAccountId, actorRole, operationPlanId, targetType, targetId, assignmentId,
                action, reason, result, requestId, null, null, null);
    }

    public TrackingAuditEventDto record(
            UUID actorAccountId,
            String actorRole,
            UUID operationPlanId,
            AssignmentTargetType targetType,
            UUID targetId,
            UUID assignmentId,
            TrackingAuditAction action,
            String reason,
            String result,
            String requestId,
            String ipAddress,
            String userAgent,
            String details) {
        return persist(actorAccountId, actorRole, operationPlanId, targetType, targetId, assignmentId,
                action, reason, result, requestId, ipAddress, userAgent, details);
    }

    private TrackingAuditEventDto persist(
            UUID actorAccountId,
            String actorRole,
            UUID operationPlanId,
            AssignmentTargetType targetType,
            UUID targetId,
            UUID assignmentId,
            TrackingAuditAction action,
            String reason,
            String result,
            String requestId,
            String ipAddress,
            String userAgent,
            String details) {
        boolean successfulSensitiveAccess = "ALLOWED".equalsIgnoreCase(result)
                && (action == TrackingAuditAction.VIEW_SELECTED_STUDENT_LAST_KNOWN
                || action == TrackingAuditAction.VIEW_SELECTED_STUDENT_TRAIL
                || action == TrackingAuditAction.VIEW_RAW_TELEMETRY
                || action == TrackingAuditAction.VIEW_INCIDENT_TRACE
                || action == TrackingAuditAction.VIEW_INCIDENT_SNAPSHOT);
        if (successfulSensitiveAccess
                && (reason == null || reason.isBlank())) {
            throw new AppException(TrackingErrorCodes.AUDIT_REASON_REQUIRED, "Audit reason is required", HttpStatus.BAD_REQUEST);
        }
        TrackingPrincipal currentPrincipal = TrackingPrincipal.from(
                SecurityContextHolder.getContext().getAuthentication()).orElse(null);
        RequestMetadata metadata = requestMetadata();
        TrackingAuditEvent event = new TrackingAuditEvent();
        event.setActorAccountId(actorAccountId != null
                ? actorAccountId : currentPrincipal == null ? null : currentPrincipal.accountId());
        event.setActorRole(actorRole != null
                ? actorRole : currentPrincipal == null ? null : currentPrincipal.role());
        event.setOperationPlanId(operationPlanId);
        event.setTargetType(targetType);
        event.setTargetId(targetId);
        event.setAssignmentId(assignmentId);
        event.setAction(action);
        event.setReason(reason);
        event.setResult(result);
        event.setRequestId(firstPresent(requestId, metadata.requestId(), UUID.randomUUID().toString()));
        event.setIpAddress(firstPresent(ipAddress, metadata.ipAddress(), null));
        event.setUserAgent(firstPresent(userAgent, metadata.userAgent(), null));
        event.setDetails(details == null || details.isBlank() ? "{}" : details);
        TrackingAuditEvent saved = repository.save(event);
        return toDto(saved);
    }

    private RequestMetadata requestMetadata() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return new RequestMetadata(null, null, null);
        }
        var request = attributes.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        String ipAddress = forwarded == null || forwarded.isBlank()
                ? request.getRemoteAddr()
                : forwarded.split(",", 2)[0].trim();
        return new RequestMetadata(request.getHeader("X-Request-ID"), ipAddress, request.getHeader("User-Agent"));
    }

    private String firstPresent(String first, String second, String fallback) {
        if (first != null && !first.isBlank()) return first;
        if (second != null && !second.isBlank()) return second;
        return fallback;
    }

    private TrackingAuditEventDto toDto(TrackingAuditEvent event) {
        return new TrackingAuditEventDto(
                event.getId(),
                event.getActorAccountId(),
                event.getActorRole(),
                event.getOperationPlanId(),
                event.getTargetType(),
                event.getTargetId(),
                event.getAssignmentId(),
                event.getAction(),
                event.getReason(),
                event.getResult(),
                event.getRequestId(),
                event.getCreatedAt()
        );
    }

    private record RequestMetadata(String requestId, String ipAddress, String userAgent) {
    }
}
