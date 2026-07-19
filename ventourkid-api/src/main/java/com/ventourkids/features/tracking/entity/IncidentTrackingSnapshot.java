package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "incident_tracking_snapshots")
public class IncidentTrackingSnapshot {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID incidentId;
    private String encryptedSnapshot;
    private String encryptionKeyVersion;
    private Instant capturedFrom;
    private Instant capturedTo;
    private Instant createdAt;
    @PrePersist void prePersist() { createdAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getIncidentId() { return incidentId; }
    public void setIncidentId(UUID value) { incidentId = value; }
    public String getEncryptedSnapshot() { return encryptedSnapshot; }
    public void setEncryptedSnapshot(String value) { encryptedSnapshot = value; }
    public String getEncryptionKeyVersion() { return encryptionKeyVersion; }
    public void setEncryptionKeyVersion(String value) { encryptionKeyVersion = value; }
    public Instant getCapturedFrom() { return capturedFrom; }
    public void setCapturedFrom(Instant value) { capturedFrom = value; }
    public Instant getCapturedTo() { return capturedTo; }
    public void setCapturedTo(Instant value) { capturedTo = value; }
}
