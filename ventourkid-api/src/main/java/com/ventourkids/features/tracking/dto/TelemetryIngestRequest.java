package com.ventourkids.features.tracking.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TelemetryIngestRequest {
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
