package com.ventourkids.features.tracking.repository;

import java.time.Instant;
import java.util.UUID;

public interface CheckpointVehicleArrivalProjection {
    UUID getCheckpointId();
    UUID getOperationVehicleId();
    String getVehicleLabel();
    Instant getArrivedAt();
    String getSource();
}
