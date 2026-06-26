package com.ventourkids.features.tracking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record MqttTelemetryPayload(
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

    public RestTelemetryRequest toRestRequest(String topicDeviceCode) {
        String resolvedDeviceCode = deviceCode == null || deviceCode.isBlank() ? topicDeviceCode : deviceCode;
        return new RestTelemetryRequest(
                resolvedDeviceCode,
                eventId,
                sequenceNo,
                nonce,
                signature,
                latitude,
                longitude,
                accuracyMeters,
                sourceType,
                batteryLevel,
                signalQuality,
                recordedAt);
    }
}
