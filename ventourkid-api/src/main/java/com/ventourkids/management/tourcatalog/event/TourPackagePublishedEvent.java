package com.ventourkids.management.tourcatalog.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published when a package transitions into PUBLISHED (from DRAFT or
 * DEACTIVATED) — future notification hooks subscribe here
 * (KTBMS-TOURPACKAGE-EDS-000 §5).
 */
public record TourPackagePublishedEvent(
        UUID tourPackageId,
        UUID actorAccountId,
        Instant occurredAt) {
}
