package com.ventourkids.management.gpsdevice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Tracker registry (ADR-RESOURCE-04) — persisted against {@code gps_devices}, the table that
 * actually exists in the schema (the ADR's minimal {@code trackers} table was never created; see
 * {@link TrackerStatusConverter}). {@code credentialRef}/{@code credentialStatus}/
 * {@code provisioningStatus} exist only to satisfy {@code gps_devices}' NOT NULL columns inherited
 * from a real device-provisioning model this registry doesn't implement — the registry never reads
 * or exposes them; they're set once at registration to clearly-labeled placeholder values.
 */
@Entity
@Table(name = "gps_devices")
public class Tracker {
    @Id
    private UUID id;

    @Column(name = "device_code", nullable = false, unique = true, length = 80)
    private String deviceCode;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "device_status", nullable = false, length = 20)
    private TrackerStatus status = TrackerStatus.AVAILABLE;

    @Column(name = "credential_ref", nullable = false, length = 160)
    private String credentialRef;

    @Column(name = "credential_status", nullable = false, length = 20)
    private String credentialStatus;

    @Column(name = "provisioning_status", nullable = false, length = 30)
    private String provisioningStatus;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        // Placeholder to satisfy gps_devices' NOT NULL provisioning columns — this registry doesn't
        // implement real device provisioning/credential issuance (see class javadoc).
        if (credentialRef == null) {
            credentialRef = "UNPROVISIONED:" + deviceCode;
        }
        if (credentialStatus == null) {
            credentialStatus = "EXPIRED";
        }
        if (provisioningStatus == null) {
            provisioningStatus = "PROVISIONING";
        }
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

    public TrackerStatus getStatus() {
        return status;
    }

    public void setStatus(TrackerStatus status) {
        this.status = status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
