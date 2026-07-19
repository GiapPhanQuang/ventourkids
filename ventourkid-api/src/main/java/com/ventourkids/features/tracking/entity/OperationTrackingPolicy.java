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
@Table(name = "operation_tracking_policies")
public class OperationTrackingPolicy {
    @Id private UUID operationPlanId;
    private int staleSeconds = 300;
    private int offlineSeconds = 900;
    private int stopSeconds = 900;
    private BigDecimal speedLimitKph = new BigDecimal("80");
    private int checkpointRadiusMeters = 100;
    private int schoolRadiusMeters = 150;
    private int selectedStudentRadiusMeters = 100;
    private int etaDelayMinutes = 10;
    private UUID updatedByAccountId;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist void prePersist() { createdAt = updatedAt = Instant.now(); }
    @PreUpdate void preUpdate() { updatedAt = Instant.now(); }
    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID value) { operationPlanId = value; }
    public int getStaleSeconds() { return staleSeconds; }
    public void setStaleSeconds(int value) { staleSeconds = value; }
    public int getOfflineSeconds() { return offlineSeconds; }
    public void setOfflineSeconds(int value) { offlineSeconds = value; }
    public int getStopSeconds() { return stopSeconds; }
    public void setStopSeconds(int value) { stopSeconds = value; }
    public BigDecimal getSpeedLimitKph() { return speedLimitKph; }
    public void setSpeedLimitKph(BigDecimal value) { speedLimitKph = value; }
    public int getCheckpointRadiusMeters() { return checkpointRadiusMeters; }
    public void setCheckpointRadiusMeters(int value) { checkpointRadiusMeters = value; }
    public int getSchoolRadiusMeters() { return schoolRadiusMeters; }
    public void setSchoolRadiusMeters(int value) { schoolRadiusMeters = value; }
    public int getSelectedStudentRadiusMeters() { return selectedStudentRadiusMeters; }
    public void setSelectedStudentRadiusMeters(int value) { selectedStudentRadiusMeters = value; }
    public int getEtaDelayMinutes() { return etaDelayMinutes; }
    public void setEtaDelayMinutes(int value) { etaDelayMinutes = value; }
    public UUID getUpdatedByAccountId() { return updatedByAccountId; }
    public void setUpdatedByAccountId(UUID value) { updatedByAccountId = value; }
    public Instant getUpdatedAt() { return updatedAt; }
}
