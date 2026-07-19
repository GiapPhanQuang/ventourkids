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
        BigDecimal speedKph,
        String qualityStatus,
        TrackerState trackerState,
        Integer batteryLevel,
        Integer signalQuality,
        String sourceType,
        Instant recordedAt,
        Instant receivedAt,
        Long lastSeenAgeSeconds,
        boolean rawDeviceMetadataVisible) {

    public TrackerLocationDto(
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
        this(assignmentId, targetType, targetId, deviceId, latitude, longitude, accuracyMeters,
                null, null, trackerState, batteryLevel, signalQuality, sourceType,
                recordedAt, null, lastSeenAgeSeconds, rawDeviceMetadataVisible);
    }
}
