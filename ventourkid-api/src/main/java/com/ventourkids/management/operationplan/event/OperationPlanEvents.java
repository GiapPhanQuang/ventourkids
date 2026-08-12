package com.ventourkids.management.operationplan.event;

import java.time.Instant;
import java.util.UUID;

/** Domain events cho Operation Plan core (EDS-000 §6). */
public final class OperationPlanEvents {
    private OperationPlanEvents() {
    }

    public record Claimed(UUID operationPlanId, UUID operatorProfileId, UUID actorAccountId, Instant occurredAt) {
    }

    public record Ready(UUID operationPlanId, UUID actorAccountId, Instant occurredAt) {
    }

    public record Started(UUID operationPlanId, UUID actorAccountId, Instant occurredAt) {
    }

    public record Completed(UUID operationPlanId, UUID actorAccountId, Instant occurredAt) {
    }
}
