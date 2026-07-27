package com.ventourkids.management.operationplan.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Uploaded insurance scan/PDF for an operation plan (G16). Stored in
 * {@code operation_plans.insurance_documents} jsonb. Status PENDING until TM verifies.
 */
public class InsuranceDocument {
    private UUID id;
    private UUID documentId;
    private String originalFilename;
    private Instant uploadedAt;
    private UUID uploadedByAccountId;
    private InsuranceStatus status = InsuranceStatus.PENDING;
    private Instant verifiedAt;
    private UUID verifiedByAccountId;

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

    public InsuranceStatus getStatus() {
        return status == null ? InsuranceStatus.PENDING : status;
    }

    public void setStatus(InsuranceStatus status) {
        this.status = status == null ? InsuranceStatus.PENDING : status;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(Instant verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public UUID getVerifiedByAccountId() {
        return verifiedByAccountId;
    }

    public void setVerifiedByAccountId(UUID verifiedByAccountId) {
        this.verifiedByAccountId = verifiedByAccountId;
    }
}
