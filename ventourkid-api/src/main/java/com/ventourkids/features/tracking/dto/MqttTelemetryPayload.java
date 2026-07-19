package com.ventourkids.features.tracking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record MqttTelemetryPayload(
        Integer protocolVersion,
        String deviceCode,
        String credentialRef,
        UUID bootId,
        UUID eventId,
        Long sequenceNo,
        String nonce,
        String signature,
        String eventType,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal accuracyMeters,
        String sourceType,
        BigDecimal speedKph,
        BigDecimal headingDegrees,
        BigDecimal altitudeMeters,
        Integer batteryLevel,
        Integer signalQuality,
        String firmwareVersion,
        Boolean buffered,
        Instant recordedAt) {

    public RestTelemetryRequest toRestRequest(String topicDeviceCode) {
        String resolvedDeviceCode = deviceCode == null || deviceCode.isBlank() ? topicDeviceCode : deviceCode;
        return new RestTelemetryRequest(
                protocolVersion,
                resolvedDeviceCode,
                credentialRef,
                bootId,
                eventId,
                sequenceNo,
                nonce,
                signature,
                eventType,
                latitude,
                longitude,
                accuracyMeters,
                sourceType,
                speedKph,
                headingDegrees,
                altitudeMeters,
                batteryLevel,
                signalQuality,
                firmwareVersion,
                buffered,
                recordedAt);
    }
}
