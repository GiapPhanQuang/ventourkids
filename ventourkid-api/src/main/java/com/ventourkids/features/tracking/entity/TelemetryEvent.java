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

    /** user_profiles.id (role_type=TOUR_GUIDE), not accounts.id */
    @Column(name = "tour_guide_id", nullable = false)
    private UUID tourGuideId;

    @Column(name = "operation_plan_id")
    private UUID operationPlanId;

    @Column(name = "operation_vehicle_id")
    private UUID operationVehicleId;

    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "ingestion_source", nullable = false, length = 10)
    private String ingestionSource; // REST

    @Column(name = "source_type", nullable = false, length = 20)
    private String sourceType; // GPS, LBS

    @Column(name = "event_type", nullable = false, length = 20)
    @Builder.Default
    private String eventType = "POSITION"; // POSITION, HEARTBEAT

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

    @Column(name = "heading_degrees", precision = 6, scale = 2)
    private BigDecimal headingDegrees;

    @Column(name = "altitude_meters", precision = 10, scale = 2)
    private BigDecimal altitudeMeters;

    @Column(name = "battery_level")
    private Integer batteryLevel;

    @Column(name = "quality_status", nullable = false, length = 30)
    @Builder.Default
    private String qualityStatus = "UNPROCESSED";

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
