package com.ventourkids.features.tracking.dto;

import java.time.Instant;
import java.util.UUID;

public record CompleteCheckpointResponse(
        UUID tourId,
        UUID operationVehicleId,
        UUID journeyId,
        UUID completedCheckpointId,
        String completedCheckpointName,
        String completedCheckpointKind,
        Instant completedAt,
        UUID currentCheckpointId,
        String currentCheckpointName,
        UUID nextCheckpointId,
        String nextCheckpointName,
        /** True when Guide just completed DROPOFF — mobile should prompt closing checklist. */
        boolean promptTourClosing) {
}
