package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "gps_devices")
public class GpsDevice {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 80)
    private String deviceCode;

    @Column(nullable = false, length = 160)
    private String credentialRef;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DeviceCredentialStatus credentialStatus = DeviceCredentialStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TrackerState trackerState = TrackerState.UNASSIGNED;

    private Instant lastSeenAt;
    private Instant lastAuthenticatedAt;
    private Instant lastMessageReceivedAt;
    private Instant lastPositionRecordedAt;
    private Instant lastHeartbeatAt;
    private Integer batteryLevel;
    private Integer signalQuality;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DeviceProvisioningStatus provisioningStatus = DeviceProvisioningStatus.READY;

    @Column(length = 1000)
    private String brokerSyncError;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getDeviceCode() {
        return deviceCode;
    }

    public void setDeviceCode(String deviceCode) {
        this.deviceCode = deviceCode;
    }

    public String getCredentialRef() {
        return credentialRef;
    }

    public void setCredentialRef(String credentialRef) {
        this.credentialRef = credentialRef;
    }

    public DeviceCredentialStatus getCredentialStatus() {
        return credentialStatus;
    }

    public void setCredentialStatus(DeviceCredentialStatus credentialStatus) {
        this.credentialStatus = credentialStatus;
    }

    public TrackerState getTrackerState() {
        return trackerState;
    }

    public void setTrackerState(TrackerState trackerState) {
        this.trackerState = trackerState;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public Instant getLastAuthenticatedAt() {
        return lastAuthenticatedAt;
    }

    public void setLastAuthenticatedAt(Instant lastAuthenticatedAt) {
        this.lastAuthenticatedAt = lastAuthenticatedAt;
    }

    public Instant getLastMessageReceivedAt() {
        return lastMessageReceivedAt;
    }

    public void setLastMessageReceivedAt(Instant lastMessageReceivedAt) {
        this.lastMessageReceivedAt = lastMessageReceivedAt;
    }

    public Instant getLastPositionRecordedAt() {
        return lastPositionRecordedAt;
    }

    public void setLastPositionRecordedAt(Instant lastPositionRecordedAt) {
        this.lastPositionRecordedAt = lastPositionRecordedAt;
    }

    public Instant getLastHeartbeatAt() {
        return lastHeartbeatAt;
    }

    public void setLastHeartbeatAt(Instant lastHeartbeatAt) {
        this.lastHeartbeatAt = lastHeartbeatAt;
    }

    public Integer getBatteryLevel() {
        return batteryLevel;
    }

    public void setBatteryLevel(Integer batteryLevel) {
        this.batteryLevel = batteryLevel;
    }

    public Integer getSignalQuality() {
        return signalQuality;
    }

    public void setSignalQuality(Integer signalQuality) {
        this.signalQuality = signalQuality;
    }

    public DeviceProvisioningStatus getProvisioningStatus() {
        return provisioningStatus;
    }

    public void setProvisioningStatus(DeviceProvisioningStatus provisioningStatus) {
        this.provisioningStatus = provisioningStatus;
    }

    public String getBrokerSyncError() {
        return brokerSyncError;
    }

    public void setBrokerSyncError(String brokerSyncError) {
        this.brokerSyncError = brokerSyncError;
    }
}
