package com.ventourkids.features.incident.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Evidence item attached to an incident report (UC-INC-02, BR-59).
 *
 * <p>Design decisions:
 * <ul>
 *   <li>Files are uploaded to Cloudinary/S3 before this record is created;
 *       {@code fileUrl} stores the resulting external URL.</li>
 *   <li>NOTE evidence has no {@code fileUrl} — only {@code noteContent}.</li>
 *   <li>Records are never deleted (BR-58) — even if the incident is closed.</li>
 *   <li>No FK on {@code incidentId} — cross-context soft reference per ADR-02.
 *       The application layer enforces incident ownership.</li>
 * </ul>
 * </p>
 */
@Entity
@Table(name = "incident_evidences")
public class IncidentEvidence {

    @Id
    private UUID id;

    /** Soft reference to the parent incident report (no DB FK — ADR-02). */
    @Column(name = "incident_id", nullable = false)
    private UUID incidentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "evidence_type", nullable = false, length = 30)
    private EvidenceType evidenceType;

    /**
     * Cloudinary/S3 URL of the uploaded file.
     * Null for NOTE-type evidence (use {@code noteContent} instead).
     */
    @Column(name = "file_url", length = 1000)
    private String fileUrl;

    /**
     * Plain-text content for NOTE-type evidence.
     * Null for media file evidence.
     */
    @Column(name = "note_content", columnDefinition = "TEXT")
    private String noteContent;

    /** Optional human-readable description of the evidence. */
    @Column(length = 500)
    private String description;

    /** Account ID of the staff who uploaded this evidence. */
    @Column(name = "uploaded_by", nullable = false)
    private UUID uploadedBy;

    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        uploadedAt = Instant.now();
    }

    // ─── Getters & Setters ────────────────────────────────────────────────────

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getIncidentId() { return incidentId; }
    public void setIncidentId(UUID incidentId) { this.incidentId = incidentId; }

    public EvidenceType getEvidenceType() { return evidenceType; }
    public void setEvidenceType(EvidenceType evidenceType) { this.evidenceType = evidenceType; }

    public String getFileUrl() { return fileUrl; }
    public void setFileUrl(String fileUrl) { this.fileUrl = fileUrl; }

    public String getNoteContent() { return noteContent; }
    public void setNoteContent(String noteContent) { this.noteContent = noteContent; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public UUID getUploadedBy() { return uploadedBy; }
    public void setUploadedBy(UUID uploadedBy) { this.uploadedBy = uploadedBy; }

    public Instant getUploadedAt() { return uploadedAt; }
}
