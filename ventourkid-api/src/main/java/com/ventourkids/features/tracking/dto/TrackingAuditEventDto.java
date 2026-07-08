package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import java.time.Instant;
import java.util.UUID;

public record TrackingAuditEventDto(
        UUID id,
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
        Instant createdAt) {
}
