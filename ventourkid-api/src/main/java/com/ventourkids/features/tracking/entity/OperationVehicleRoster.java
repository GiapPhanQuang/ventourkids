package com.ventourkids.features.tracking.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity(name = "TrackingOperationVehicleRoster")
@Table(name = "operation_vehicle_rosters")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OperationVehicleRoster {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    @Column(name = "operation_vehicle_id", nullable = false)
    private UUID operationVehicleId;

    @Column(name = "roster_student_id", nullable = false)
    private UUID rosterStudentId;

    @Column(name = "assigned_by_account_id")
    private UUID assignedByAccountId;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    @Column(name = "unassigned_at")
    private Instant unassignedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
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
