package com.ventourkids.management.operationplan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Student → vehicle assignment history (replaces the dropped {@code operation_groups} /
 * {@code operation_group_id} direct-FK model). Reassigning a student deactivates the previous row
 * ({@code active=false}, {@code unassignedAt} set) instead of overwriting it, so past assignments
 * stay auditable.
 */
@Entity
@Table(name = "operation_vehicle_rosters")
public class OperationVehicleRoster {
    @Id
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    @Column(name = "operation_vehicle_id", nullable = false)
    private UUID operationVehicleId;

    @Column(name = "roster_student_id", nullable = false)
    private UUID rosterStudentId;

    @Column(name = "assigned_by_account_id")
    private UUID assignedByAccountId;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    @Column(name = "unassigned_at")
    private Instant unassignedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (assignedAt == null) {
            assignedAt = now;
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getOperationPlanId() {
        return operationPlanId;
    }

    public void setOperationPlanId(UUID operationPlanId) {
        this.operationPlanId = operationPlanId;
    }

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public void setOperationVehicleId(UUID operationVehicleId) {
        this.operationVehicleId = operationVehicleId;
    }

    public UUID getRosterStudentId() {
        return rosterStudentId;
    }

    public void setRosterStudentId(UUID rosterStudentId) {
        this.rosterStudentId = rosterStudentId;
    }

    public UUID getAssignedByAccountId() {
        return assignedByAccountId;
    }

    public void setAssignedByAccountId(UUID assignedByAccountId) {
        this.assignedByAccountId = assignedByAccountId;
    }

    public boolean isActive() {
        return active;
    }

    public void deactivate(Instant unassignedAt) {
        this.active = false;
        this.unassignedAt = unassignedAt;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public Instant getUnassignedAt() {
        return unassignedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
