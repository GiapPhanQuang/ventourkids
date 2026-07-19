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
@Table(name = "latest_tracker_locations")
public class LatestTrackerLocation {
    @Id private UUID assignmentId;
    private UUID telemetryEventId;
    private UUID deviceId;
    private UUID operationPlanId;
    private String targetType;
    private UUID targetId;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private BigDecimal accuracyMeters;
    private BigDecimal speedKph;
    private Integer batteryLevel;
    private Integer signalQuality;
    private String qualityStatus;
    private Instant recordedAt;
    private Instant receivedAt;
    private Instant updatedAt;

    @PrePersist @PreUpdate void touch() { updatedAt = Instant.now(); }
    public UUID getAssignmentId() { return assignmentId; }
    public void setAssignmentId(UUID value) { assignmentId = value; }
    public UUID getTelemetryEventId() { return telemetryEventId; }
    public void setTelemetryEventId(UUID value) { telemetryEventId = value; }
    public UUID getDeviceId() { return deviceId; }
    public void setDeviceId(UUID value) { deviceId = value; }
    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID value) { operationPlanId = value; }
    public String getTargetType() { return targetType; }
    public void setTargetType(String value) { targetType = value; }
    public UUID getTargetId() { return targetId; }
    public void setTargetId(UUID value) { targetId = value; }
    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal value) { latitude = value; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal value) { longitude = value; }
    public BigDecimal getAccuracyMeters() { return accuracyMeters; }
    public void setAccuracyMeters(BigDecimal value) { accuracyMeters = value; }
    public BigDecimal getSpeedKph() { return speedKph; }
    public void setSpeedKph(BigDecimal value) { speedKph = value; }
    public Integer getBatteryLevel() { return batteryLevel; }
    public void setBatteryLevel(Integer value) { batteryLevel = value; }
    public Integer getSignalQuality() { return signalQuality; }
    public void setSignalQuality(Integer value) { signalQuality = value; }
    public String getQualityStatus() { return qualityStatus; }
    public void setQualityStatus(String value) { qualityStatus = value; }
    public Instant getRecordedAt() { return recordedAt; }
    public void setRecordedAt(Instant value) { recordedAt = value; }
    public Instant getReceivedAt() { return receivedAt; }
    public void setReceivedAt(Instant value) { receivedAt = value; }
}

