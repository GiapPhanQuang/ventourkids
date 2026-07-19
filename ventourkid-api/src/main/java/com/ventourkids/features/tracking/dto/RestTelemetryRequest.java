package com.ventourkids.features.tracking.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record RestTelemetryRequest(
        @Min(1) @Max(2) Integer protocolVersion,
        @NotBlank @Size(max = 80) String deviceCode,
        @Size(max = 160) String credentialRef,
        UUID bootId,
        UUID eventId,
        Long sequenceNo,
        @NotBlank @Size(max = 180) String nonce,
        @NotBlank @Size(max = 180) String signature,
        @Size(max = 20) String eventType,
        @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
        @DecimalMin("0.0") @DecimalMax("10000.0") BigDecimal accuracyMeters,
        @Size(max = 20) String sourceType,
        @DecimalMin("0.0") @DecimalMax("1000.0") BigDecimal speedKph,
        @DecimalMin("0.0") @DecimalMax(value = "360.0", inclusive = false) BigDecimal headingDegrees,
        @DecimalMin("-1000.0") @DecimalMax("30000.0") BigDecimal altitudeMeters,
        @Min(0) @Max(100) Integer batteryLevel,
        @Min(0) @Max(100) Integer signalQuality,
        @Size(max = 80) String firmwareVersion,
        Boolean buffered,
        @NotNull Instant recordedAt) {

    public RestTelemetryRequest(
            String deviceCode,
            UUID eventId,
            Long sequenceNo,
            String nonce,
            String signature,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal accuracyMeters,
            String sourceType,
            Integer batteryLevel,
            Integer signalQuality,
            Instant recordedAt) {
        this(1, deviceCode, null, null, eventId, sequenceNo, nonce, signature,
                "POSITION", latitude, longitude, accuracyMeters, sourceType,
                null, null, null, batteryLevel, signalQuality, null, false, recordedAt);
    }

    public int resolvedProtocolVersion() {
        return protocolVersion == null ? 1 : protocolVersion;
    }

    public String resolvedEventType() {
        return eventType == null || eventType.isBlank() ? "POSITION" : eventType;
    }

    public boolean isBuffered() {
        return Boolean.TRUE.equals(buffered);
    }
}
