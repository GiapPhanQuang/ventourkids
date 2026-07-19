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
@Table(name = "tracking_geofence_states")
public class TrackingGeofenceState {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID operationPlanId;
    private UUID assignmentId;
    private String fenceType;
    private UUID fenceReferenceId;
    private boolean inside;
    private int consecutiveSamples;
    private Instant candidateSince;
    private Instant lastTransitionAt;
    private Instant lastEvaluatedAt;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist void prePersist() { createdAt = updatedAt = Instant.now(); }
    @PreUpdate void preUpdate() { updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID value) { operationPlanId = value; }
    public UUID getAssignmentId() { return assignmentId; }
    public void setAssignmentId(UUID value) { assignmentId = value; }
    public String getFenceType() { return fenceType; }
    public void setFenceType(String value) { fenceType = value; }
    public UUID getFenceReferenceId() { return fenceReferenceId; }
    public void setFenceReferenceId(UUID value) { fenceReferenceId = value; }
    public boolean isInside() { return inside; }
    public void setInside(boolean value) { inside = value; }
    public int getConsecutiveSamples() { return consecutiveSamples; }
    public void setConsecutiveSamples(int value) { consecutiveSamples = value; }
    public Instant getCandidateSince() { return candidateSince; }
    public void setCandidateSince(Instant value) { candidateSince = value; }
    public Instant getLastTransitionAt() { return lastTransitionAt; }
    public void setLastTransitionAt(Instant value) { lastTransitionAt = value; }
    public Instant getLastEvaluatedAt() { return lastEvaluatedAt; }
    public void setLastEvaluatedAt(Instant value) { lastEvaluatedAt = value; }
}

