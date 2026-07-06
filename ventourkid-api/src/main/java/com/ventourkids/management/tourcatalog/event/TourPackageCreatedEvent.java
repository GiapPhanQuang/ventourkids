package com.ventourkids.management.tourcatalog.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published after a tour package is created as DRAFT (KTBMS-TOURPACKAGE-EDS-000 §5).
 */
public record TourPackageCreatedEvent(
        UUID tourPackageId,
        UUID actorAccountId,
        Instant occurredAt) {
}
