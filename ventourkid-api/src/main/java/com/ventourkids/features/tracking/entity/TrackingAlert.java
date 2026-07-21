package com.ventourkids.features.tracking.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tracking_alerts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrackingAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    @Column(name = "assignment_id")
    private UUID assignmentId;

    @Column(name = "device_id")
    private UUID deviceId;

    @Column(name = "alert_type", nullable = false, length = 40)
    private String alertType;

    @Column(name = "severity", nullable = false, length = 20)
    private String severity; // INFO, WARNING, CRITICAL

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "OPEN"; // OPEN, ACKNOWLEDGED, RESOLVED, SUPPRESSED

    @Column(name = "dedupe_key", nullable = false, length = 240)
    private String dedupeKey;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "message", nullable = false, length = 1000)
    private String message;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private String evidence = "{}";

    @Column(name = "first_occurred_at", nullable = false)
    private Instant firstOccurredAt;

    @Column(name = "last_occurred_at", nullable = false)
    private Instant lastOccurredAt;

    @Column(name = "acknowledged_by_account_id")
    private UUID acknowledgedByAccountId;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "resolved_by_account_id")
    private UUID resolvedByAccountId;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolution_note", length = 1000)
    private String resolutionNote;

    @Column(name = "escalation_level", nullable = false)
    @Builder.Default
    private Integer escalationLevel = 0;

    @Column(name = "next_escalation_at")
    private Instant nextEscalationAt;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (updatedAt == null) updatedAt = Instant.now();
        if (firstOccurredAt == null) firstOccurredAt = Instant.now();
        if (lastOccurredAt == null) lastOccurredAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
