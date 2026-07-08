package com.ventourkids.management.activity.event;

import com.ventourkids.management.activity.entity.ActivityStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Published on every ACTIVE ⇄ INACTIVE transition of an activity — no
 * dedicated history table by design (ADR-08, mirrors ADR-06).
 */
public record ActivityStatusChangedEvent(
        UUID activityId,
        ActivityStatus fromStatus,
        ActivityStatus toStatus,
        UUID actorAccountId,
        Instant occurredAt) {
}
