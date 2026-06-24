package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import java.time.Instant;

@Data
@Entity
@Table(name = "raw_telemetry")
public class RawTelemetry {
    @Id
    private String id;
    private String deviceCode;
    private String payload;
    private Instant receivedAt;
}
