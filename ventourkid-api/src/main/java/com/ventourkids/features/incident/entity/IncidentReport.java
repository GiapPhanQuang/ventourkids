package com.ventourkids.features.incident.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

/**
 * Core incident report entity (Epic 17 — UC-INC-01, UC-GUI-03, UC-EMG-01).
 *
 * <p>Design decisions:
 * <ul>
 *   <li>Records are never deleted — only status-transitioned (BR-58).</li>
 *   <li>{@code affectedStudentIds} is stored as a raw JSON/text column
 *       (cross-context reference to Identity students — no FK per ADR-02).</li>
 *   <li>{@code lastKnownTrackerSnapshot} and {@code lastCheckpointId} are
 *       populated automatically by the service when {@code type == LOST_STUDENT}
 *       (UC-EMG-01).</li>
 *   <li>{@code isOfflineCreated} flags reports submitted from offline field
 *       operations (FR-21) so the sync timestamp can be audited separately.</li>
 * </ul>
 * </p>
 */
@Entity
@Table(name = "incident_reports")
public class IncidentReport {

    @Id
    private UUID id;

    /** Raw UUID of the tour this incident belongs to (cross-context, no FK). */
    @Column(name = "tour_id", nullable = false)
    private UUID tourId;

    /**
     * Optional tour instance / operation plan reference.
     * Null if the incident is created before an instance is assigned.
     */
    @Column(name = "tour_instance_id")
    private UUID tourInstanceId;

    /**
     * Operation plan link written by the tracking incident flow.
     * Read-only here so saves from this entity do not clear a value they did not load.
     */
    @Column(name = "operation_plan_id", insertable = false, updatable = false)
    private UUID operationPlanId;

    /** Account ID of the staff who created the report (Guide or Teacher). */
    @Column(name = "reporter_id", nullable = false)
    private UUID reporterId;

    @Enumerated(EnumType.STRING)
    @Column(name = "reporter_role", nullable = false, length = 30)
    private ReporterRole reporterRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "incident_type", nullable = false, length = 30)
    private IncidentType incidentType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IncidentSeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IncidentStatus status = IncidentStatus.OPEN;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    /**
     * Time the incident actually occurred (may differ from {@code createdAt}
     * when reported in arrears or in offline mode).
     */
    @Column(name = "incident_time", nullable = false)
    private Instant incidentTime;

    /** Free-text location description (e.g. "Bãi đỗ xe khu A") or GPS coords. */
    @Column(name = "location_text", length = 500)
    private String locationText;

    /** Latitude at the time of reporting; null if unavailable. */
    private Double latitude;

    /** Longitude at the time of reporting; null if unavailable. */
    private Double longitude;

    /**
     * JSON array of student account IDs affected by this incident.
     * Cross-context raw reference — not a FK list (ADR-02).
     * Example: {@code ["uuid1","uuid2"]}
     */
    @Column(name = "affected_student_ids", columnDefinition = "TEXT")
    private String affectedStudentIds;

    /**
     * Last confirmed checkpoint ID at the time of reporting.
     * Auto-populated for LOST_STUDENT incidents (UC-EMG-01).
     */
    @Column(name = "last_checkpoint_id")
    private UUID lastCheckpointId;

    /**
     * Snapshot of the last tracker telemetry for the affected student(s)
     * at the time of reporting. Stored as JSON text for audit.
     * Auto-populated for LOST_STUDENT incidents (UC-EMG-01).
     */
    @Column(name = "last_tracker_snapshot", columnDefinition = "TEXT")
    private String lastTrackerSnapshot;

    /** Immutable operational context captured when a LOST_STUDENT incident is raised. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "operational_context_snapshot", columnDefinition = "jsonb")
    private Map<String, Object> operationalContextSnapshot = new LinkedHashMap<>();

    /**
     * Account ID of the Tour Manager who acknowledged the incident (UC-INC-03).
     * Null until acknowledged.
     */
    @Column(name = "acknowledged_by")
    private UUID acknowledgedBy;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    /**
     * Account ID of the Tour Manager who resolved the incident (UC-INC-05).
     * Null until resolved.
     */
    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolution_note", columnDefinition = "TEXT")
    private String resolutionNote;

    /**
     * True when the report was created offline and later synced (FR-21, BR-85).
     * Allows audit of field vs. server submission timestamps.
     */
    @Column(name = "is_offline_created", nullable = false)
    private boolean offlineCreated = false;

    /**
     * Append-only evidence list (UC-INC-02, BR-59). Stored as jsonb on the report row.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidences", columnDefinition = "jsonb", nullable = false)
    private List<IncidentEvidenceItem> evidences = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    // ─── Getters & Setters ────────────────────────────────────────────────────

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getTourId() { return tourId; }
    public void setTourId(UUID tourId) { this.tourId = tourId; }

    public UUID getTourInstanceId() { return tourInstanceId; }
    public void setTourInstanceId(UUID tourInstanceId) { this.tourInstanceId = tourInstanceId; }

    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID operationPlanId) { this.operationPlanId = operationPlanId; }

    public UUID getReporterId() { return reporterId; }
    public void setReporterId(UUID reporterId) { this.reporterId = reporterId; }

    public ReporterRole getReporterRole() { return reporterRole; }
    public void setReporterRole(ReporterRole reporterRole) { this.reporterRole = reporterRole; }

    public IncidentType getIncidentType() { return incidentType; }
    public void setIncidentType(IncidentType incidentType) { this.incidentType = incidentType; }

    public IncidentSeverity getSeverity() { return severity; }
    public void setSeverity(IncidentSeverity severity) { this.severity = severity; }

    public IncidentStatus getStatus() { return status; }
    public void setStatus(IncidentStatus status) { this.status = status; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Instant getIncidentTime() { return incidentTime; }
    public void setIncidentTime(Instant incidentTime) { this.incidentTime = incidentTime; }

    public String getLocationText() { return locationText; }
    public void setLocationText(String locationText) { this.locationText = locationText; }

    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }

    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }

    public String getAffectedStudentIds() { return affectedStudentIds; }
    public void setAffectedStudentIds(String affectedStudentIds) { this.affectedStudentIds = affectedStudentIds; }

    public UUID getLastCheckpointId() { return lastCheckpointId; }
    public void setLastCheckpointId(UUID lastCheckpointId) { this.lastCheckpointId = lastCheckpointId; }

    public String getLastTrackerSnapshot() { return lastTrackerSnapshot; }
    public void setLastTrackerSnapshot(String lastTrackerSnapshot) { this.lastTrackerSnapshot = lastTrackerSnapshot; }
    public Map<String, Object> getOperationalContextSnapshot() { return operationalContextSnapshot; }
    public void setOperationalContextSnapshot(Map<String, Object> value) {
        this.operationalContextSnapshot = value == null ? new LinkedHashMap<>() : new LinkedHashMap<>(value);
    }

    public UUID getAcknowledgedBy() { return acknowledgedBy; }
    public void setAcknowledgedBy(UUID acknowledgedBy) { this.acknowledgedBy = acknowledgedBy; }

    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(Instant acknowledgedAt) { this.acknowledgedAt = acknowledgedAt; }

    public UUID getResolvedBy() { return resolvedBy; }
    public void setResolvedBy(UUID resolvedBy) { this.resolvedBy = resolvedBy; }

    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }

    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String resolutionNote) { this.resolutionNote = resolutionNote; }

    public boolean isOfflineCreated() { return offlineCreated; }
    public void setOfflineCreated(boolean offlineCreated) { this.offlineCreated = offlineCreated; }

    public List<IncidentEvidenceItem> getEvidences() { return evidences; }
    public void setEvidences(List<IncidentEvidenceItem> evidences) {
        this.evidences = evidences == null ? new ArrayList<>() : evidences;
    }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
