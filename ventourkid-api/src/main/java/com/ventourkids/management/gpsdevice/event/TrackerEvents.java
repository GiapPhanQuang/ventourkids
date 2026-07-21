package com.ventourkids.management.gpsdevice.event;

import java.time.Instant;
import java.util.UUID;

/** Domain events cho Tracker registry (EDS-000 §5). */
public final class TrackerEvents {
    private TrackerEvents() {
    }

    public record Registered(UUID trackerId, String deviceCode, UUID actorAccountId, Instant occurredAt) {
    }

    public record StatusChanged(UUID trackerId, String fromStatus, String toStatus, String reason,
                                UUID actorAccountId, Instant occurredAt) {
    }
}
