package com.ventourkids.features.incident.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * One evidence entry stored inside {@code incident_reports.evidences} jsonb (UC-INC-02, BR-59).
 */
public class IncidentEvidenceItem {

    private UUID id;
    private EvidenceType evidenceType;
    private String fileUrl;
    private String noteContent;
    private String description;
    private UUID uploadedBy;
    private Instant uploadedAt;
    private UUID documentMetadataId;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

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
    public void setUploadedAt(Instant uploadedAt) { this.uploadedAt = uploadedAt; }

    public UUID getDocumentMetadataId() { return documentMetadataId; }
    public void setDocumentMetadataId(UUID documentMetadataId) {
        this.documentMetadataId = documentMetadataId;
    }
}
