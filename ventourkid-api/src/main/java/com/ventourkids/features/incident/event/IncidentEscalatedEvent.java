package com.ventourkids.features.incident.event;

import com.ventourkids.features.incident.entity.IncidentSeverity;

import java.time.Instant;
import java.util.UUID;

/**
 * Published when an incident is escalated — either manually by Tour Manager
 * (UC-INC-04) or automatically by the system timer (BR-102).
 *
 * <p>{@code isAutoEscalated} distinguishes system-triggered escalations
 * from manual ones for audit purposes.</p>
 */
public record IncidentEscalatedEvent(
        UUID incidentId,
        UUID tourId,
        IncidentSeverity previousSeverity,
        IncidentSeverity newSeverity,
        UUID actorId,
        boolean isAutoEscalated,
        String reason,
        Instant occurredAt) {
}
