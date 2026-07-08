package com.ventourkids.management.tourcatalog.event;

import com.ventourkids.management.tourcatalog.entity.TourPackageStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Published on every status transition (KTBMS-TOURPACKAGE-EDS-000 §5) — the
 * future auditlog module subscribes here; no history table by design.
 */
public record TourPackageStatusChangedEvent(
        UUID tourPackageId,
        TourPackageStatus fromStatus,
        TourPackageStatus toStatus,
        UUID actorAccountId,
        Instant occurredAt) {
}
