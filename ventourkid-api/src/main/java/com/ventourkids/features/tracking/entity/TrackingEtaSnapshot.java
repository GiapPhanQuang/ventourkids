package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tracking_eta_snapshots")
public class TrackingEtaSnapshot {
    @Id private UUID assignmentId;
    private UUID checkpointId;
    private BigDecimal distanceMeters;
    private BigDecimal durationSeconds;
    private Instant estimatedArrivalAt;
    private boolean delayed;
    private String providerStatus;
    private BigDecimal originLatitude;
    private BigDecimal originLongitude;
    private Instant calculatedAt;
    private Instant lastSuccessfulAt;
    private Instant updatedAt;

    @PrePersist @PreUpdate void touch() { updatedAt = Instant.now(); }
    public UUID getAssignmentId() { return assignmentId; }
    public void setAssignmentId(UUID value) { assignmentId = value; }
    public UUID getCheckpointId() { return checkpointId; }
    public void setCheckpointId(UUID value) { checkpointId = value; }
    public BigDecimal getDistanceMeters() { return distanceMeters; }
    public void setDistanceMeters(BigDecimal value) { distanceMeters = value; }
    public BigDecimal getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(BigDecimal value) { durationSeconds = value; }
    public Instant getEstimatedArrivalAt() { return estimatedArrivalAt; }
    public void setEstimatedArrivalAt(Instant value) { estimatedArrivalAt = value; }
    public boolean isDelayed() { return delayed; }
    public void setDelayed(boolean value) { delayed = value; }
    public String getProviderStatus() { return providerStatus; }
    public void setProviderStatus(String value) { providerStatus = value; }
    public BigDecimal getOriginLatitude() { return originLatitude; }
    public void setOriginLatitude(BigDecimal value) { originLatitude = value; }
    public BigDecimal getOriginLongitude() { return originLongitude; }
    public void setOriginLongitude(BigDecimal value) { originLongitude = value; }
    public Instant getCalculatedAt() { return calculatedAt; }
    public void setCalculatedAt(Instant value) { calculatedAt = value; }
    public Instant getLastSuccessfulAt() { return lastSuccessfulAt; }
    public void setLastSuccessfulAt(Instant value) { lastSuccessfulAt = value; }
}
