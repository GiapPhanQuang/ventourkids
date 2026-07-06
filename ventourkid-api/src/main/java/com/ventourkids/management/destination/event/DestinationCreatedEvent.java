package com.ventourkids.management.destination.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published after a destination partner is created (KTBMS-DESTINATION-EDS-000 §5).
 */
public record DestinationCreatedEvent(
        UUID destinationId,
        UUID actorAccountId,
        Instant occurredAt) {
}
