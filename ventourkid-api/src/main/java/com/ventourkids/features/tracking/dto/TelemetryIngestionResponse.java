package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.TrackerState;

import java.time.Instant;
import java.util.UUID;

public record TelemetryIngestionResponse(
        UUID telemetryId,
        UUID deviceId,
        UUID assignmentId,
        TrackerState trackerState,
        Instant receivedAt) {
}
