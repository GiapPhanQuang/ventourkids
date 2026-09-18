package com.ventourkids.features.incident.event;

import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentType;

import java.time.Instant;
import java.util.UUID;

/**
 * Published after a new incident report is created (UC-INC-01, UC-GUI-03).
 *
 * <p>Notification module listens to this event and notifies the Tour Manager
 * with priority based on {@code severity} (FR-24).</p>
 */
public record IncidentCreatedEvent(
        UUID incidentId,
        UUID tourId,
        UUID tourInstanceId,
        IncidentType incidentType,
        IncidentSeverity severity,
        UUID reporterId,
        String title,
        java.util.List<UUID> affectedStudentIds,
        Instant occurredAt) {
}
