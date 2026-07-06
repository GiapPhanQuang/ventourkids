package com.ventourkids.management.destination.event;

import com.ventourkids.management.destination.entity.DestinationStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Published on every ACTIVE ⇄ INACTIVE transition — replaces a dedicated
 * history table by design (ADR-06 §Consequences; future auditlog module
 * subscribes here).
 */
public record DestinationStatusChangedEvent(
        UUID destinationId,
        DestinationStatus fromStatus,
        DestinationStatus toStatus,
        UUID actorAccountId,
        Instant occurredAt) {
}
