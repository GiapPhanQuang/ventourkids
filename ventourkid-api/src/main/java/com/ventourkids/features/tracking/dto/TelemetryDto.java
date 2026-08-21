package com.ventourkids.features.tracking.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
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
        private UUID operationPlanId;
        private String ingestionSource; // REST
        private String sourceType; // GPS, LBS
        private String eventType; // POSITION, HEARTBEAT
        private UUID eventId;
        private BigDecimal latitude;
        private BigDecimal longitude;
        @JsonAlias("accuracy")
        private BigDecimal accuracyMeters;
        private BigDecimal headingDegrees;
        private BigDecimal altitudeMeters;
        private Integer batteryLevel;
        private Instant recordedAt;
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
        private String status;
        private String message;
        private Instant receivedAt;
    }
}
