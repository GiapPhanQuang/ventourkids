package com.ventourkids.features.tracking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PreciseTelemetryDto(
        UUID telemetryId,
        UUID deviceId,
        UUID assignmentId,
        UUID eventId,
        Long sequenceNo,
        BigDecimal latitude,
        BigDecimal longitude,
        Integer batteryLevel,
        Instant recordedAt,
        Instant receivedAt) {
}
