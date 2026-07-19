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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tracking_alerts")
public class TrackingAlert {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID operationPlanId;
    private UUID assignmentId;
    private UUID deviceId;
    @Enumerated(EnumType.STRING) private TrackingAlertType alertType;
    @Enumerated(EnumType.STRING) private TrackingAlertSeverity severity;
    @Enumerated(EnumType.STRING) private TrackingAlertStatus status = TrackingAlertStatus.OPEN;
    private String dedupeKey;
    private String title;
    private String message;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String evidence = "{}";
    private Instant firstOccurredAt;
    private Instant lastOccurredAt;
    private UUID acknowledgedByAccountId;
    private Instant acknowledgedAt;
    private UUID resolvedByAccountId;
    private Instant resolvedAt;
    private String resolutionNote;
    private int escalationLevel;
    private Instant nextEscalationAt;
    private Instant createdAt;
    private Instant updatedAt;

    @PrePersist void prePersist() { createdAt = updatedAt = Instant.now(); }
    @PreUpdate void preUpdate() { updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID value) { operationPlanId = value; }
    public UUID getAssignmentId() { return assignmentId; }
    public void setAssignmentId(UUID value) { assignmentId = value; }
    public UUID getDeviceId() { return deviceId; }
    public void setDeviceId(UUID value) { deviceId = value; }
    public TrackingAlertType getAlertType() { return alertType; }
    public void setAlertType(TrackingAlertType value) { alertType = value; }
    public TrackingAlertSeverity getSeverity() { return severity; }
    public void setSeverity(TrackingAlertSeverity value) { severity = value; }
    public TrackingAlertStatus getStatus() { return status; }
    public void setStatus(TrackingAlertStatus value) { status = value; }
    public String getDedupeKey() { return dedupeKey; }
    public void setDedupeKey(String value) { dedupeKey = value; }
    public String getTitle() { return title; }
    public void setTitle(String value) { title = value; }
    public String getMessage() { return message; }
    public void setMessage(String value) { message = value; }
    public String getEvidence() { return evidence; }
    public void setEvidence(String value) { evidence = value; }
    public Instant getFirstOccurredAt() { return firstOccurredAt; }
    public void setFirstOccurredAt(Instant value) { firstOccurredAt = value; }
    public Instant getLastOccurredAt() { return lastOccurredAt; }
    public void setLastOccurredAt(Instant value) { lastOccurredAt = value; }
    public UUID getAcknowledgedByAccountId() { return acknowledgedByAccountId; }
    public void setAcknowledgedByAccountId(UUID value) { acknowledgedByAccountId = value; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(Instant value) { acknowledgedAt = value; }
    public UUID getResolvedByAccountId() { return resolvedByAccountId; }
    public void setResolvedByAccountId(UUID value) { resolvedByAccountId = value; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant value) { resolvedAt = value; }
    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String value) { resolutionNote = value; }
    public int getEscalationLevel() { return escalationLevel; }
    public void setEscalationLevel(int value) { escalationLevel = value; }
    public Instant getNextEscalationAt() { return nextEscalationAt; }
    public void setNextEscalationAt(Instant value) { nextEscalationAt = value; }
}

