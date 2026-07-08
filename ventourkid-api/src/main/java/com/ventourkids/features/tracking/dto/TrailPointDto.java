package com.ventourkids.features.tracking.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record TrailPointDto(
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal accuracyMeters,
        String sourceType,
        Integer batteryLevel,
        Instant recordedAt) {
}
