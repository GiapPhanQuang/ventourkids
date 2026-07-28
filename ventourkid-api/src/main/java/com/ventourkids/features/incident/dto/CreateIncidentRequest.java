package com.ventourkids.features.incident.dto;

import com.ventourkids.features.incident.entity.IncidentSeverity;
import com.ventourkids.features.incident.entity.IncidentType;
import com.ventourkids.features.incident.entity.ReporterRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Request body for creating an incident report (UC-INC-01, UC-GUI-03).
 *
 * <p>Tour Guide or Teacher submits this from the mobile app.
 * The server validates assignment (BR-101) before persisting.</p>
 */
public class CreateIncidentRequest {

    @NotNull
    private UUID tourId;

    /** Optional — links to a specific operation-plan instance. */
    private UUID tourInstanceId;

    @NotNull
    private ReporterRole reporterRole;

    @NotNull
    private IncidentType incidentType;

    @NotNull
    private IncidentSeverity severity;

    @NotBlank
    @Size(max = 300)
    private String title;

    @Size(max = 5000)
    private String description;

    /**
     * Actual time the incident occurred.
     * May differ from submission time if reported in arrears or offline.
     */
    @NotNull
    private Instant incidentTime;

    @Size(max = 500)
    private String locationText;

    private Double latitude;
    private Double longitude;

    /**
     * UUIDs of affected students.
     * May be empty for non-student incidents (e.g. vehicle delay).
     */
    private List<UUID> affectedStudentIds;

    /**
     * True when the report was created offline and is being synced now (FR-21).
     */
    private boolean offlineCreated = false;

    /** Optional evidence items submitted together with the report (UC-INC-02). */
    @Valid
    private List<AttachEvidenceRequest> evidences;

    // ─── Getters & Setters ────────────────────────────────────────────────────

    public UUID getTourId() { return tourId; }
    public void setTourId(UUID tourId) { this.tourId = tourId; }

    public UUID getTourInstanceId() { return tourInstanceId; }
    public void setTourInstanceId(UUID tourInstanceId) { this.tourInstanceId = tourInstanceId; }

    public ReporterRole getReporterRole() { return reporterRole; }
    public void setReporterRole(ReporterRole reporterRole) { this.reporterRole = reporterRole; }

    public IncidentType getIncidentType() { return incidentType; }
    public void setIncidentType(IncidentType incidentType) { this.incidentType = incidentType; }

    public IncidentSeverity getSeverity() { return severity; }
    public void setSeverity(IncidentSeverity severity) { this.severity = severity; }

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

    public List<UUID> getAffectedStudentIds() { return affectedStudentIds; }
    public void setAffectedStudentIds(List<UUID> affectedStudentIds) {
        this.affectedStudentIds = affectedStudentIds;
    }

    public boolean isOfflineCreated() { return offlineCreated; }
    public void setOfflineCreated(boolean offlineCreated) { this.offlineCreated = offlineCreated; }

    public List<AttachEvidenceRequest> getEvidences() { return evidences; }
    public void setEvidences(List<AttachEvidenceRequest> evidences) { this.evidences = evidences; }
}
