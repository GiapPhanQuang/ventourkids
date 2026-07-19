package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "vehicle_journeys")
public class VehicleJourney {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID operationPlanId;
    private UUID operationVehicleId;
    private LocalDate serviceDate;
    private String status = "READY";
    private Instant departedAt;
    private Instant arrivedAt;
    private Instant completedAt;
    private UUID startedByAccountId;
    private UUID completedByAccountId;
    @Version private long version;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist void prePersist() { createdAt = updatedAt = Instant.now(); }
    @PreUpdate void preUpdate() { updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID value) { operationPlanId = value; }
    public UUID getOperationVehicleId() { return operationVehicleId; }
    public void setOperationVehicleId(UUID value) { operationVehicleId = value; }
    public LocalDate getServiceDate() { return serviceDate; }
    public void setServiceDate(LocalDate value) { serviceDate = value; }
    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }
    public Instant getDepartedAt() { return departedAt; }
    public void setDepartedAt(Instant value) { departedAt = value; }
    public Instant getArrivedAt() { return arrivedAt; }
    public void setArrivedAt(Instant value) { arrivedAt = value; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant value) { completedAt = value; }
    public UUID getStartedByAccountId() { return startedByAccountId; }
    public void setStartedByAccountId(UUID value) { startedByAccountId = value; }
    public void setCompletedByAccountId(UUID value) { completedByAccountId = value; }
    public UUID getCompletedByAccountId() { return completedByAccountId; }
}

