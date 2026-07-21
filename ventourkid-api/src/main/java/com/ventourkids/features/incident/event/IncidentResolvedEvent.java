package com.ventourkids.features.incident.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published when an incident is resolved by the Tour Manager (UC-INC-05).
 *
 * <p>Notification module uses this event to notify affected parents (if the
 * incident involved their child) and relevant school/tour staff.</p>
 */
public record IncidentResolvedEvent(
        UUID incidentId,
        UUID tourId,
        UUID resolvedBy,
        String resolutionNote,
        Instant occurredAt) {
}
