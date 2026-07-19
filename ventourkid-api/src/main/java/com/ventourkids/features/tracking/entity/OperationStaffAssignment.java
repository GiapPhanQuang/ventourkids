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
@Table(name = "operation_staff_assignments")
public class OperationStaffAssignment {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID operationPlanId;
    private UUID accountId;
    private String dutyRole;
    private String status = "ACTIVE";
    private UUID assignedByAccountId;
    private Instant assignedAt;
    private Instant validFrom;
    private Instant validUntil;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist void prePersist() {
        Instant now = Instant.now();
        assignedAt = assignedAt == null ? now : assignedAt;
        validFrom = validFrom == null ? now : validFrom;
        createdAt = updatedAt = now;
    }
    @PreUpdate void preUpdate() { updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID value) { operationPlanId = value; }
    public UUID getAccountId() { return accountId; }
    public void setAccountId(UUID value) { accountId = value; }
    public String getDutyRole() { return dutyRole; }
    public void setDutyRole(String value) { dutyRole = value; }
    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }
    public UUID getAssignedByAccountId() { return assignedByAccountId; }
    public void setAssignedByAccountId(UUID value) { assignedByAccountId = value; }
    public Instant getAssignedAt() { return assignedAt; }
    public Instant getValidFrom() { return validFrom; }
    public void setValidFrom(Instant value) { validFrom = value; }
    public Instant getValidUntil() { return validUntil; }
    public void setValidUntil(Instant value) { validUntil = value; }
}

