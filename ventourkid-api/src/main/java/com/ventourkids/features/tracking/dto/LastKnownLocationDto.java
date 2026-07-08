package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackerState;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LastKnownLocationDto(
        UUID assignmentId,
        AssignmentTargetType targetType,
        UUID targetId,
        BigDecimal latitude,
        BigDecimal longitude,
        Instant recordedAt,
        TrackerState trackerState,
        Long lastSeenAgeSeconds,
        Integer batteryLevel,
        String sourceType) {
}
