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
@Table(name = "incident_reports")
public class TrackingIncident {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID tourId;
    private UUID tourInstanceId;
    private UUID operationPlanId;
    private UUID reporterId;
    private String reporterRole;
    private String incidentType;
    private String severity;
    private String status = "OPEN";
    private String title;
    private String description;
    private Instant incidentTime;
    private String locationText;
    private Double latitude;
    private Double longitude;
    private String affectedStudentIds;
    private UUID lastCheckpointId;
    private String lastTrackerSnapshot;
    private UUID acknowledgedBy;
    private Instant acknowledgedAt;
    private UUID resolvedBy;
    private Instant resolvedAt;
    private String resolutionNote;
    private boolean isOfflineCreated;
    private String idempotencyKey;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        createdAt = updatedAt = now;
        incidentTime = incidentTime == null ? now : incidentTime;
    }

    @PreUpdate
    void preUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getTourId() { return tourId; }
    public void setTourId(UUID value) { tourId = value; }
    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID value) { operationPlanId = value; }
    public UUID getReporterId() { return reporterId; }
    public void setReporterId(UUID value) { reporterId = value; }
    public String getReporterRole() { return reporterRole; }
    public void setReporterRole(String value) { reporterRole = value; }
    public String getIncidentType() { return incidentType; }
    public void setIncidentType(String value) { incidentType = value; }
    public String getSeverity() { return severity; }
    public void setSeverity(String value) { severity = value; }
    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }
    public String getTitle() { return title; }
    public void setTitle(String value) { title = value; }
    public String getDescription() { return description; }
    public void setDescription(String value) { description = value; }
    public Instant getIncidentTime() { return incidentTime; }
    public void setIncidentTime(Instant value) { incidentTime = value; }
    public String getLocationText() { return locationText; }
    public void setLocationText(String value) { locationText = value; }
    public Double getLatitude() { return latitude; }
    public void setLatitude(Double value) { latitude = value; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double value) { longitude = value; }
    public String getAffectedStudentIds() { return affectedStudentIds; }
    public void setAffectedStudentIds(String value) { affectedStudentIds = value; }
    public UUID getLastCheckpointId() { return lastCheckpointId; }
    public void setLastCheckpointId(UUID value) { lastCheckpointId = value; }
    public UUID getAcknowledgedBy() { return acknowledgedBy; }
    public void setAcknowledgedBy(UUID value) { acknowledgedBy = value; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(Instant value) { acknowledgedAt = value; }
    public UUID getResolvedBy() { return resolvedBy; }
    public void setResolvedBy(UUID value) { resolvedBy = value; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant value) { resolvedAt = value; }
    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String value) { resolutionNote = value; }
    public boolean isOfflineCreated() { return isOfflineCreated; }
    public void setOfflineCreated(boolean value) { isOfflineCreated = value; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String value) { idempotencyKey = value; }
    public Instant getCreatedAt() { return createdAt; }
}
