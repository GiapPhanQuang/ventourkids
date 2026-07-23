package com.ventourkids.management.operationplan.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

/**
 * Student → vehicle assignment history (replaces the dropped {@code operation_groups} /
 * {@code operation_group_id} direct-FK model). Reassigning a student deactivates the previous row
 * instead of overwriting it, so past assignments stay auditable.
 */
@Entity
@Table(name = "operation_vehicle_rosters")
public class OperationVehicleRoster implements Persistable<UUID> {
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
    private Instant assignedAt = Instant.now();

    @Column(name = "unassigned_at")
    private Instant unassignedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Transient
    private boolean isNew = true;

    protected OperationVehicleRoster() {
    }

    public OperationVehicleRoster(UUID operationPlanId,
                                  UUID operationVehicleId,
                                  UUID rosterStudentId,
                                  UUID assignedByAccountId) {
        this.id = UUID.randomUUID();
        this.operationPlanId = operationPlanId;
        this.operationVehicleId = operationVehicleId;
        this.rosterStudentId = rosterStudentId;
        this.assignedByAccountId = assignedByAccountId;
    }

    public void unassign(Instant at) {
        this.active = false;
        this.unassignedAt = at;
        this.updatedAt = at;
    }

    public void reassign(UUID operationVehicleId, UUID assignedByAccountId, Instant at) {
        this.operationVehicleId = operationVehicleId;
        this.assignedByAccountId = assignedByAccountId;
        this.active = true;
        this.assignedAt = at;
        this.unassignedAt = null;
        this.updatedAt = at;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    public UUID getOperationPlanId() {
        return operationPlanId;
    }

    public UUID getOperationVehicleId() {
        return operationVehicleId;
    }

    public UUID getRosterStudentId() {
        return rosterStudentId;
    }

    public UUID getAssignedByAccountId() {
        return assignedByAccountId;
    }

    public boolean isActive() {
        return active;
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
