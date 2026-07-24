package com.ventourkids.features.incident.dto;

import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentStatus;
import com.ventourkids.features.incident.entity.IncidentType;

import java.time.Instant;
import java.util.UUID;

/**
 * Lightweight summary response for incident list views (web dashboard, mobile list).
 */
public record IncidentSummaryResponse(
        UUID id,
        UUID tourId,
        IncidentType incidentType,
        IncidentSeverity severity,
        IncidentStatus status,
        String title,
        Instant incidentTime,
        String locationText,
        int affectedStudentCount,
        Instant createdAt,
        Instant updatedAt) {
}
