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

import java.util.UUID;

@Service
@Transactional
public class TrackingAuditPersistenceService {
    private final TrackingAuditEventRepository repository;

    public TrackingAuditPersistenceService(TrackingAuditEventRepository repository) {
        this.repository = repository;
    }

    public TrackingAuditEventDto record(UUID actorAccountId, String actorRole, UUID operationPlanId,
                                        AssignmentTargetType targetType, UUID targetId, UUID assignmentId,
                                        TrackingAuditAction action, String reason, String result, String requestId) {
        boolean successfulSensitiveAccess = "ALLOWED".equalsIgnoreCase(result)
                && (action == TrackingAuditAction.VIEW_SELECTED_STUDENT_LAST_KNOWN
                || action == TrackingAuditAction.VIEW_SELECTED_STUDENT_TRAIL
                || action == TrackingAuditAction.VIEW_RAW_TELEMETRY
                || action == TrackingAuditAction.VIEW_INCIDENT_TRACE);
        if (successfulSensitiveAccess
                && (reason == null || reason.isBlank())) {
            throw new AppException(TrackingErrorCodes.AUDIT_REASON_REQUIRED, "Audit reason is required", HttpStatus.BAD_REQUEST);
        }
        TrackingAuditEvent event = new TrackingAuditEvent();
        event.setActorAccountId(actorAccountId);
        event.setActorRole(actorRole);
        event.setOperationPlanId(operationPlanId);
        event.setTargetType(targetType);
        event.setTargetId(targetId);
        event.setAssignmentId(assignmentId);
        event.setAction(action);
        event.setReason(reason);
        event.setResult(result);
        event.setRequestId(requestId);
        TrackingAuditEvent saved = repository.save(event);
        return toDto(saved);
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
}
