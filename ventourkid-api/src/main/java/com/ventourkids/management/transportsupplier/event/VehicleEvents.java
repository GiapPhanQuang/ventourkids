package com.ventourkids.management.transportsupplier.event;

import java.time.Instant;
import java.util.UUID;

/** Domain events cho Vehicle (EDS-000 §5). */
public final class VehicleEvents {
    private VehicleEvents() {
    }

    public record VehicleCreated(UUID vehicleId, String plateNumber, UUID actorAccountId, Instant occurredAt) {
    }

    public record VehicleUpdated(UUID vehicleId, UUID actorAccountId, Instant occurredAt) {
    }

    public record VehicleStatusChanged(UUID vehicleId, String fromStatus, String toStatus,
                                       UUID actorAccountId, Instant occurredAt) {
    }
}
