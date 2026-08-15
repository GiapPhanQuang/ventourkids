package com.ventourkids.features.tracking.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tracker_assignments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrackerAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "device_id", nullable = false)
    private UUID deviceId;

    @Column(name = "operation_plan_id")
    private UUID operationPlanId;

    @Column(name = "operation_vehicle_id")
    private UUID operationVehicleId;

    @Column(name = "roster_student_id")
    private UUID rosterStudentId;

    @Column(name = "target_type", nullable = false, length = 30)
    private String targetType; // VEHICLE, SELECTED_STUDENT, GROUP

    @Column(name = "target_id")
    private UUID targetId;

    @Column(name = "assigned_by_account_id")
    private UUID assignedByAccountId;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "replaced", nullable = false)
    @Builder.Default
    private boolean replaced = false;

    @Column(name = "selected_tracker_reason")
    private String selectedTrackerReason;

    @Column(name = "school_confirmed_authorization")
    @Builder.Default
    private boolean schoolConfirmedAuthorization = true;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private Long version = 0L;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "last_location", columnDefinition = "jsonb")
    private String lastLocation;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "geofence_states", columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private String geofenceStates = "{}";

    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)
    @Column(name = "assigned_at")
    private Instant assignedAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)
    @Column(name = "replaced_at")
    private Instant replacedAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)
    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (updatedAt == null) updatedAt = Instant.now();
        if (assignedAt == null) assignedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
