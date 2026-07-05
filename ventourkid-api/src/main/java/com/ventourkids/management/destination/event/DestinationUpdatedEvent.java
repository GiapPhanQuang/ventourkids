package com.ventourkids.management.destination.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published after a destination partner's fields are updated (KTBMS-DESTINATION-EDS-000 §5).
 */
public record DestinationUpdatedEvent(
        UUID destinationId,
        UUID actorAccountId,
        Instant occurredAt) {
}
