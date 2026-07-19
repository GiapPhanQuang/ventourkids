package com.ventourkids.features.tracking.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.entity.TrackingAlertSeverity;
import com.ventourkids.features.tracking.entity.TrackingAlertStatus;
import com.ventourkids.features.tracking.entity.TrackingAlertType;

import java.time.Instant;
import java.util.UUID;

public record TrackingAlertDto(
        UUID id,
        UUID operationPlanId,
        UUID assignmentId,
        TrackingAlertType type,
        TrackingAlertSeverity severity,
        TrackingAlertStatus status,
        String title,
        String message,
        JsonNode evidence,
        Instant firstOccurredAt,
        Instant lastOccurredAt,
        UUID acknowledgedByAccountId,
        Instant acknowledgedAt,
        UUID resolvedByAccountId,
        Instant resolvedAt,
        String resolutionNote,
        int escalationLevel,
        Instant nextEscalationAt) {
    public static TrackingAlertDto from(TrackingAlert value, ObjectMapper objectMapper) {
        JsonNode evidence;
        try {
            evidence = objectMapper.readTree(value.getEvidence());
        } catch (Exception ignored) {
            evidence = objectMapper.createObjectNode();
        }
        return new TrackingAlertDto(value.getId(), value.getOperationPlanId(), value.getAssignmentId(),
                value.getAlertType(), value.getSeverity(), value.getStatus(), value.getTitle(), value.getMessage(),
                evidence, value.getFirstOccurredAt(), value.getLastOccurredAt(), value.getAcknowledgedByAccountId(),
                value.getAcknowledgedAt(), value.getResolvedByAccountId(), value.getResolvedAt(),
                value.getResolutionNote(), value.getEscalationLevel(), value.getNextEscalationAt());
    }
}
