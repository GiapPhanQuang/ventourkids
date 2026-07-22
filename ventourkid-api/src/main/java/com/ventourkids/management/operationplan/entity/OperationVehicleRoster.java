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
 * Assigns a roster student to an operation vehicle (replaces legacy operation_group_id on students).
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

    public boolean isActive() {
        return active;
    }
}
