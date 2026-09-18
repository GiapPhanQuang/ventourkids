package com.ventourkids.features.tracking.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Progress of itinerary stops for one vehicle on a tour.
 * ARRIVED = ARRIVAL event (GEOFENCE); COMPLETED = DEPARTURE event (GUIDE tick).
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
            UUID destinationId,
            String status,
            Instant arrivedAt,
            Instant completedAt,
            boolean activityDone) {
    }
}
