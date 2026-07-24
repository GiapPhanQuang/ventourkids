package com.ventourkids.management.operationplan.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * A single uploaded insurance scan/PDF for an operation plan (G16, EDS-002 §6). Plain value object
 * (NOT a JPA {@code @Entity}) — stored as one element of the {@code operation_plans.insurance_documents}
 * jsonb array (see {@link OperationPlan#getInsuranceDocuments()}), not a dedicated table (2026-07-24:
 * simplified from an earlier standalone-table design — this is just a file reference, nothing to model).
 *
 * <p>{@code documentId} references {@code document_metadata.id} (S3-backed, shared with Contract's
 * signed file). NOT a raw URL — presigned URLs expire, so they are always regenerated on read.
 */
public class InsuranceDocument {
    private UUID id;
    private UUID documentId;
    private String originalFilename;
    private Instant uploadedAt;
    private UUID uploadedByAccountId;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getDocumentId() {
        return documentId;
    }

    public void setDocumentId(UUID documentId) {
        this.documentId = documentId;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(Instant uploadedAt) {
        this.uploadedAt = uploadedAt;
    }

    public UUID getUploadedByAccountId() {
        return uploadedByAccountId;
    }

    public void setUploadedByAccountId(UUID uploadedByAccountId) {
        this.uploadedByAccountId = uploadedByAccountId;
    }
}
