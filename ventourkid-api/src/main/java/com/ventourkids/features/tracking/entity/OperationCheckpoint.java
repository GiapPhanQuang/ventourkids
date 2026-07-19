package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "operation_checkpoints")
public class OperationCheckpoint {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID operationPlanId;
    private UUID sourceItemId;
    private String checkpointType;
    private int sequenceNo;
    private String name;
    private String address;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private int radiusMeters = 100;
    private String locationStatus = "READY";
    private int geocodeAttempts;
    private Instant nextGeocodeAttemptAt;
    private String geocodeError;
    private Instant plannedArrivalAt;
    private Instant plannedDepartureAt;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist void prePersist() {
        createdAt = updatedAt = Instant.now();
        if (nextGeocodeAttemptAt == null) nextGeocodeAttemptAt = Instant.now();
    }
    @PreUpdate void preUpdate() { updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID value) { operationPlanId = value; }
    public String getCheckpointType() { return checkpointType; }
    public void setCheckpointType(String value) { checkpointType = value; }
    public int getSequenceNo() { return sequenceNo; }
    public void setSequenceNo(int value) { sequenceNo = value; }
    public String getName() { return name; }
    public void setName(String value) { name = value; }
    public String getAddress() { return address; }
    public void setAddress(String value) { address = value; }
    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal value) { latitude = value; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal value) { longitude = value; }
    public int getRadiusMeters() { return radiusMeters; }
    public void setRadiusMeters(int value) { radiusMeters = value; }
    public String getLocationStatus() { return locationStatus; }
    public void setLocationStatus(String value) { locationStatus = value; }
    public int getGeocodeAttempts() { return geocodeAttempts; }
    public void setGeocodeAttempts(int value) { geocodeAttempts = value; }
    public Instant getNextGeocodeAttemptAt() { return nextGeocodeAttemptAt; }
    public void setNextGeocodeAttemptAt(Instant value) { nextGeocodeAttemptAt = value; }
    public String getGeocodeError() { return geocodeError; }
    public void setGeocodeError(String value) { geocodeError = value; }
    public Instant getPlannedArrivalAt() { return plannedArrivalAt; }
    public Instant getPlannedDepartureAt() { return plannedDepartureAt; }
}

