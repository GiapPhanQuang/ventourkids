package com.ventourkids.features.tracking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class TelemetryDto {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TelemetryIngestRequest {
        private String deviceCode;
        private String credentialRef;
        private Integer protocolVersion;
        private String ingestionSource; // REST, MQTT
        private String sourceType; // GPS, LBS
        private String eventType; // POSITION, HEARTBEAT, SOS
        private UUID eventId;
        private BigDecimal latitude;
        private BigDecimal longitude;
        private BigDecimal accuracyMeters;
        private BigDecimal speedKph;
        private BigDecimal headingDegrees;
        private BigDecimal altitudeMeters;
        private Integer batteryLevel;
        private Integer signalQuality;
        private Long sequenceNo;
        private UUID bootId;
        private String firmwareVersion;
        private Boolean buffered;
        private Instant recordedAt;
        private Integer cellMcc;
        private Integer cellMnc;
        private Long cellTac;
        private Long cellId;
        private String nonce;
        private String signature;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TelemetryBatchRequest {
        private List<TelemetryIngestRequest> events;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TelemetryIngestResponse {
        private UUID eventId;
        private UUID deviceId;
        private UUID assignmentId;
        private String signalStatus;
        private String status;
        private String message;
        private Instant receivedAt;
    }
}
