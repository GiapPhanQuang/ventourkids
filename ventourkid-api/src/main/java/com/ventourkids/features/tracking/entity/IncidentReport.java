package com.ventourkids.features.tracking.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity(name = "TrackingIncidentReport")
@Table(name = "incident_reports")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IncidentReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tour_id", nullable = false)
    private UUID tourId;

    @Column(name = "tour_instance_id")
    private UUID tourInstanceId;

    @Column(name = "operation_plan_id")
    private UUID operationPlanId;

    @Column(name = "reporter_id", nullable = false)
    private UUID reporterId;

    @Column(name = "reporter_role", nullable = false, length = 30)
    private String reporterRole;

    @Column(name = "incident_type", nullable = false, length = 30)
    private String incidentType;

    @Column(name = "severity", nullable = false, length = 20)
    private String severity;

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "OPEN";

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "incident_time", nullable = false)
    private Instant incidentTime;

    @Column(name = "location_text", length = 500)
    private String locationText;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "affected_student_ids")
    private String affectedStudentIds;

    @Column(name = "last_checkpoint_id")
    private UUID lastCheckpointId;

    @Column(name = "last_tracker_snapshot", columnDefinition = "TEXT")
    private String lastTrackerSnapshot;

    @Column(name = "acknowledged_by")
    private UUID acknowledgedBy;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolution_note", columnDefinition = "TEXT")
    private String resolutionNote;

    @Column(name = "is_offline_created", nullable = false)
    @Builder.Default
    private boolean isOfflineCreated = false;

    @Column(name = "idempotency_key", length = 120)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tracking_snapshots", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private String trackingSnapshots = "[]";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidences", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private String evidences = "[]";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (updatedAt == null) updatedAt = Instant.now();
        if (incidentTime == null) incidentTime = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
