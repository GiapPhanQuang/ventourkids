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
@Table(name = "operation_vehicles")
public class OperationVehicle {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID operationPlanId;
    private UUID bookingVersionVehicleId;
    private String vehicleCode;
    private String plateNumber;
    private String vehicleType;
    private Integer capacity;
    private String status = "ACTIVE";
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist void prePersist() { createdAt = updatedAt = Instant.now(); }
    @PreUpdate void preUpdate() { updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID value) { operationPlanId = value; }
    public UUID getBookingVersionVehicleId() { return bookingVersionVehicleId; }
    public void setBookingVersionVehicleId(UUID value) { bookingVersionVehicleId = value; }
    public String getVehicleCode() { return vehicleCode; }
    public void setVehicleCode(String value) { vehicleCode = value; }
    public String getPlateNumber() { return plateNumber; }
    public void setPlateNumber(String value) { plateNumber = value; }
    public String getVehicleType() { return vehicleType; }
    public void setVehicleType(String value) { vehicleType = value; }
    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer value) { capacity = value; }
    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }
}

