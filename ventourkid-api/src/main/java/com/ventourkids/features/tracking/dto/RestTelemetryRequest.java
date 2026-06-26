package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record RestTelemetryRequest(
        @NotBlank String deviceCode,
        UUID eventId,
        Long sequenceNo,
        @NotBlank String nonce,
        @NotBlank String signature,
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
        BigDecimal accuracyMeters,
        @NotBlank String sourceType,
        @Min(0) @Max(100) Integer batteryLevel,
        @Min(0) @Max(100) Integer signalQuality,
        @NotNull Instant recordedAt) {
}
