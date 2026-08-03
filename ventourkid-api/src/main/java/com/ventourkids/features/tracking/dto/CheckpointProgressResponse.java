package com.ventourkids.features.tracking.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Progress of itinerary stops for one vehicle on a tour.
 * Completed = DEPARTURE event (GUIDE tick) on {@code operation_checkpoint_events}.
 */
public record CheckpointProgressResponse(
        UUID tourId,
        UUID operationVehicleId,
        UUID journeyId,
        UUID currentCheckpointId,
        String currentCheckpointName,
        UUID nextCheckpointId,
        String nextCheckpointName,
        List<CheckpointStopStatus> checkpoints) {

    public record CheckpointStopStatus(
            UUID id,
            int sortOrder,
            String kind,
            String name,
            String status,
            Instant completedAt) {
    }
}
