package com.ventourkids.features.tracking.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "telemetry_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TelemetryEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "device_id", nullable = false)
    private UUID deviceId;

    @Column(name = "credential_id")
    private UUID credentialId;

    @Column(name = "assignment_id")
    private UUID assignmentId;

    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "ingestion_source", nullable = false, length = 10)
    private String ingestionSource; // REST, MQTT

    @Column(name = "source_type", nullable = false, length = 20)
    private String sourceType; // GPS, LBS

    @Column(name = "event_type", nullable = false, length = 20)
    @Builder.Default
    private String eventType = "POSITION"; // POSITION, HEARTBEAT, SOS

    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "filtered_latitude", precision = 9, scale = 6)
    private BigDecimal filteredLatitude;

    @Column(name = "filtered_longitude", precision = 9, scale = 6)
    private BigDecimal filteredLongitude;

    @Column(name = "accuracy_meters", precision = 38, scale = 2)
    private BigDecimal accuracyMeters;

    @Column(name = "speed_kph", precision = 7, scale = 2)
    private BigDecimal speedKph;

    @Column(name = "derived_speed_kph", precision = 7, scale = 2)
    private BigDecimal derivedSpeedKph;

    @Column(name = "heading_degrees", precision = 6, scale = 2)
    private BigDecimal headingDegrees;

    @Column(name = "altitude_meters", precision = 10, scale = 2)
    private BigDecimal altitudeMeters;

    @Column(name = "battery_level")
    private Integer batteryLevel;

    @Column(name = "signal_quality")
    private Integer signalQuality;

    @Column(name = "boot_id")
    private UUID bootId;

    @Column(name = "sequence_no")
    private Long sequenceNo;

    @Column(name = "firmware_version", length = 80)
    private String firmwareVersion;

    @Column(name = "buffered", nullable = false)
    @Builder.Default
    private boolean buffered = false;

    @Column(name = "nonce_hash", nullable = false, length = 96)
    private String nonceHash;

    @Column(name = "signature_hash", nullable = false, length = 96)
    private String signatureHash;

    @Column(name = "protocol_version", nullable = false)
    @Builder.Default
    private Integer protocolVersion = 1;

    @Column(name = "quality_status", nullable = false, length = 30)
    @Builder.Default
    private String qualityStatus = "UNPROCESSED"; // UNPROCESSED, ACCEPTED, DEGRADED, OUTLIER

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "quality_flags", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private String qualityFlags = "[]";

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @PrePersist
    protected void onCreate() {
        if (receivedAt == null) receivedAt = Instant.now();
        if (recordedAt == null) recordedAt = Instant.now();
    }
}
