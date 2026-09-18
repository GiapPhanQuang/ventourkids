package com.ventourkids.management.operationplan.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Group travel insurance for an operation plan (G16). Stored in
 * {@code operation_plans.insurance_documents} jsonb — one certificate covers the whole tour.
 */
public class InsuranceDocument {
    private UUID id;
    private UUID documentId;
    private String originalFilename;
    private String insurerName;
    private String policyNumber;
    private LocalDate effectiveFrom;
    private LocalDate effectiveTo;
    private Integer coveredParticipantCount;
    private Long coverageAmountPerPerson;
    private Long premiumFee;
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

    public String getInsurerName() {
        return insurerName;
    }

    public void setInsurerName(String insurerName) {
        this.insurerName = insurerName;
    }

    public String getPolicyNumber() {
        return policyNumber;
    }

    public void setPolicyNumber(String policyNumber) {
        this.policyNumber = policyNumber;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public void setEffectiveFrom(LocalDate effectiveFrom) {
        this.effectiveFrom = effectiveFrom;
    }

    public LocalDate getEffectiveTo() {
        return effectiveTo;
    }

    public void setEffectiveTo(LocalDate effectiveTo) {
        this.effectiveTo = effectiveTo;
    }

    public Integer getCoveredParticipantCount() {
        return coveredParticipantCount;
    }

    public void setCoveredParticipantCount(Integer coveredParticipantCount) {
        this.coveredParticipantCount = coveredParticipantCount;
    }

    public Long getCoverageAmountPerPerson() {
        return coverageAmountPerPerson;
    }

    public void setCoverageAmountPerPerson(Long coverageAmountPerPerson) {
        this.coverageAmountPerPerson = coverageAmountPerPerson;
    }

    public Long getPremiumFee() {
        return premiumFee;
    }

    public void setPremiumFee(Long premiumFee) {
        this.premiumFee = premiumFee;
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
