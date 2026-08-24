package com.ventourkids.features.incident.dto;

import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.entity.IncidentType;
import com.ventourkids.features.incident.entity.ReporterRole;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Full incident detail response — used by mobile and web detail views.
 */
public record IncidentReportResponse(
        UUID id,
        UUID tourId,
        UUID tourInstanceId,
        UUID reporterId,
        ReporterRole reporterRole,
        String tourName,
        String schoolName,
        String reporterName,
        IncidentType incidentType,
        IncidentSeverity severity,
        IncidentStatus status,
        String title,
        String description,
        Instant incidentTime,
        String locationText,
        Double latitude,
        Double longitude,
        List<UUID> affectedStudentIds,
        List<AffectedStudentRef> affectedStudents,
        UUID lastCheckpointId,
        UUID acknowledgedBy,
        Instant acknowledgedAt,
        UUID resolvedBy,
        Instant resolvedAt,
        String resolutionNote,
        boolean offlineCreated,
        List<IncidentEvidenceResponse> evidences,
        Map<String, Object> operationalContextSnapshot,
        Instant createdAt,
        Instant updatedAt) {

    public IncidentReportResponse withoutCoordinates(Map<String, Object> snapshot, String locationOverride) {
        return new IncidentReportResponse(
                id, tourId, tourInstanceId, reporterId, reporterRole, tourName, schoolName, reporterName,
                incidentType, severity, status, title, description, incidentTime,
                locationOverride != null ? locationOverride : locationText,
                null, null, affectedStudentIds, affectedStudents, lastCheckpointId,
                acknowledgedBy, acknowledgedAt, resolvedBy, resolvedAt, resolutionNote,
                offlineCreated, evidences, snapshot, createdAt, updatedAt);
    }
}
