package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "operation_vehicle_rosters")
public class OperationVehicleRoster {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID operationPlanId;
    private UUID operationVehicleId;
    private UUID rosterStudentId;
    private UUID assignedByAccountId;
    private boolean active = true;
    private Instant assignedAt;
    private Instant unassignedAt;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist void prePersist() { Instant now = Instant.now(); assignedAt = now; createdAt = updatedAt = now; }
    @PreUpdate void preUpdate() { updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID value) { operationPlanId = value; }
    public UUID getOperationVehicleId() { return operationVehicleId; }
    public void setOperationVehicleId(UUID value) { operationVehicleId = value; }
    public UUID getRosterStudentId() { return rosterStudentId; }
    public void setRosterStudentId(UUID value) { rosterStudentId = value; }
    public UUID getAssignedByAccountId() { return assignedByAccountId; }
    public void setAssignedByAccountId(UUID value) { assignedByAccountId = value; }
    public boolean isActive() { return active; }
    public void setActive(boolean value) { active = value; }
    public Instant getAssignedAt() { return assignedAt; }
    public Instant getUnassignedAt() { return unassignedAt; }
    public void setUnassignedAt(Instant value) { unassignedAt = value; }
}

