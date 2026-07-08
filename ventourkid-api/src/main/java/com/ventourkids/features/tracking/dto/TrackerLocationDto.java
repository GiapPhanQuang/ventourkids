package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackerState;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TrackerLocationDto(
        UUID assignmentId,
        AssignmentTargetType targetType,
        UUID targetId,
        UUID deviceId,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal accuracyMeters,
        TrackerState trackerState,
        Integer batteryLevel,
        Integer signalQuality,
        String sourceType,
        Instant recordedAt,
        Long lastSeenAgeSeconds,
        boolean rawDeviceMetadataVisible) {
}
