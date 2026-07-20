package com.ventourkids.management.transportsupplier.event;

import java.time.Instant;
import java.util.UUID;

/** Domain events cho Transport Provider (EDS-000 §5). */
public final class TransportProviderEvents {
    private TransportProviderEvents() {
    }

    public record Created(UUID providerId, UUID actorAccountId, Instant occurredAt) {
    }

    public record Updated(UUID providerId, UUID actorAccountId, Instant occurredAt) {
    }

    public record StatusChanged(UUID providerId, String fromStatus, String toStatus,
                                UUID actorAccountId, Instant occurredAt) {
    }
}
