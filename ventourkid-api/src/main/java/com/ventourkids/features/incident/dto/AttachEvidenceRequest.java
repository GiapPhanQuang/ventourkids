package com.ventourkids.features.incident.dto;

import java.util.UUID;

import com.ventourkids.features.incident.entity.EvidenceType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request body for attaching evidence to an existing incident (UC-INC-02, BR-59).
 *
 * <p>The client must upload files to Cloudinary/S3 first and provide the
 * resulting URL in {@code fileUrl}.  For {@code NOTE} evidence, set only
 * {@code noteContent} and leave {@code fileUrl} null.</p>
 */
public class AttachEvidenceRequest {

    @NotNull
    private EvidenceType evidenceType;

    /** Cloudinary/S3 URL of the uploaded file. Null for NOTE type. */
    @Size(max = 1000)
    private String fileUrl;

    /** Text content for NOTE evidence. Null for file-based evidence. */
    private String noteContent;

    @Size(max = 500)
    private String description;

    /** Optional storage reference — used to refresh presigned URLs when serving detail. */
    private UUID documentMetadataId;

    // ─── Getters & Setters ────────────────────────────────────────────────────

    public EvidenceType getEvidenceType() { return evidenceType; }
    public void setEvidenceType(EvidenceType evidenceType) { this.evidenceType = evidenceType; }

    public String getFileUrl() { return fileUrl; }
    public void setFileUrl(String fileUrl) { this.fileUrl = fileUrl; }

    public String getNoteContent() { return noteContent; }
    public void setNoteContent(String noteContent) { this.noteContent = noteContent; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public UUID getDocumentMetadataId() { return documentMetadataId; }
    public void setDocumentMetadataId(UUID documentMetadataId) {
        this.documentMetadataId = documentMetadataId;
    }
}
