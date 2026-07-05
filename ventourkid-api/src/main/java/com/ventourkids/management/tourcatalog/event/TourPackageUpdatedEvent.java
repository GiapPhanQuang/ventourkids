package com.ventourkids.management.tourcatalog.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published after a tour package's fields are updated (KTBMS-TOURPACKAGE-EDS-000 §5).
 */
public record TourPackageUpdatedEvent(
        UUID tourPackageId,
        UUID actorAccountId,
        Instant occurredAt) {
}
