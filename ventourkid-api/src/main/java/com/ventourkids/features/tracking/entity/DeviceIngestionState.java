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
@Table(name = "device_ingestion_state")
public class DeviceIngestionState {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID deviceId;
    private UUID bootId;
    private long highestSequenceNo = -1;
    private Instant highestRecordedAt;
    private Instant lastReceivedAt;
    private String firmwareVersion;
    private long sequenceGapCount;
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

    public UUID getId() { return id; }
    public UUID getDeviceId() { return deviceId; }
    public void setDeviceId(UUID deviceId) { this.deviceId = deviceId; }
    public UUID getBootId() { return bootId; }
    public void setBootId(UUID bootId) { this.bootId = bootId; }
    public long getHighestSequenceNo() { return highestSequenceNo; }
    public void setHighestSequenceNo(long value) { this.highestSequenceNo = value; }
    public Instant getHighestRecordedAt() { return highestRecordedAt; }
    public void setHighestRecordedAt(Instant value) { this.highestRecordedAt = value; }
    public Instant getLastReceivedAt() { return lastReceivedAt; }
    public void setLastReceivedAt(Instant value) { this.lastReceivedAt = value; }
    public String getFirmwareVersion() { return firmwareVersion; }
    public void setFirmwareVersion(String value) { this.firmwareVersion = value; }
    public long getSequenceGapCount() { return sequenceGapCount; }
    public void setSequenceGapCount(long value) { this.sequenceGapCount = value; }
}

