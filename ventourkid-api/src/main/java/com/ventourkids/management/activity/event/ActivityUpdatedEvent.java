package com.ventourkids.management.activity.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Published after a catalog activity's fields are updated (KTBMS-ACTIVITY-EDS-000 §5).
 */
public record ActivityUpdatedEvent(
        UUID activityId,
        UUID actorAccountId,
        Instant occurredAt) {
}
