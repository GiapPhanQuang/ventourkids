package com.ventourkids.features.tracking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TelemetryPayload {
    private String deviceCode;
    private String hardwareId;
    private String secret;
    private Double lat;
    private Double lng;
    private Integer battery;
    private Integer signal;
    private Instant timestamp;
}
