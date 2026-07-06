package com.ventourkids.management.activity.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published after a catalog activity is created (KTBMS-ACTIVITY-EDS-000 §5).
 */
public record ActivityCreatedEvent(
        UUID activityId,
        UUID actorAccountId,
        Instant occurredAt) {
}
