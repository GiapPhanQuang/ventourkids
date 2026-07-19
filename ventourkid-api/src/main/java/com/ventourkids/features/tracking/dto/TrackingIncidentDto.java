package com.ventourkids.features.tracking.dto;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.entity.TrackingIncident;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record TrackingIncidentDto(
        UUID id,
        UUID operationPlanId,
        UUID reporterId,
        String reporterRole,
        String incidentType,
        String severity,
        String status,
        String title,
        String description,
        Instant incidentTime,
        String locationText,
        Double latitude,
        Double longitude,
        Set<UUID> affectedRosterStudentIds,
        UUID lastCheckpointId,
        boolean offlineCreated,
        UUID acknowledgedBy,
        Instant acknowledgedAt,
        UUID resolvedBy,
        Instant resolvedAt,
        String resolutionNote,
        Instant createdAt) {
    public static TrackingIncidentDto from(TrackingIncident value, ObjectMapper objectMapper) {
        Set<UUID> students;
        try {
            students = objectMapper.readValue(value.getAffectedStudentIds(), new TypeReference<>() {});
        } catch (Exception ignored) {
            students = Set.of();
        }
        return new TrackingIncidentDto(value.getId(), value.getOperationPlanId(), value.getReporterId(),
                value.getReporterRole(), value.getIncidentType(), value.getSeverity(), value.getStatus(),
                value.getTitle(), value.getDescription(), value.getIncidentTime(), value.getLocationText(),
                value.getLatitude(), value.getLongitude(), students, value.getLastCheckpointId(),
                value.isOfflineCreated(), value.getAcknowledgedBy(), value.getAcknowledgedAt(), value.getResolvedBy(),
                value.getResolvedAt(), value.getResolutionNote(), value.getCreatedAt());
    }
}
