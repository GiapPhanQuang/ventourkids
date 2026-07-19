package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.TrackingEtaSnapshot;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TrackingEtaDto(
        UUID assignmentId,
        UUID checkpointId,
        BigDecimal distanceMeters,
        BigDecimal durationSeconds,
        Instant estimatedArrivalAt,
        boolean delayed,
        String providerStatus,
        Instant calculatedAt) {
    public static TrackingEtaDto from(TrackingEtaSnapshot value) {
        return new TrackingEtaDto(value.getAssignmentId(), value.getCheckpointId(), value.getDistanceMeters(),
                value.getDurationSeconds(), value.getEstimatedArrivalAt(), value.isDelayed(),
                value.getProviderStatus(), value.getCalculatedAt());
    }
}
