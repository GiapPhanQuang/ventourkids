package com.ventourkids.features.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Contract linked to a specific BookingVersion (not the Booking directly) — see ADR-02, ADR-04.
 * Status is independent from BookingStatus. A rejected Contract is kept (not deleted/updated);
 * a re-upload after rejection creates a NEW Contract row for the same bookingVersionId.
 */
@Entity
@Table(name = "contracts")
public class Contract {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_version_id", nullable = false)
    private BookingVersion bookingVersion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contract_template_id")
    private ContractTemplate contractTemplate;

    @Column(columnDefinition = "text")
    private String content;

    /**
     * References {@code DocumentMetadata.id} (identity feature) for the uploaded signed file.
     * NOT a raw URL — presigned S3 URLs expire after 15 minutes (see AwsS3ContractStorageService),
     * so the URL must always be regenerated on read, never persisted.
     */
    @Column(name = "signed_document_id")
    private UUID signedDocumentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ContractStatus status = ContractStatus.DRAFT;

    @Column(name = "rejection_reason", length = 2000)
    private String rejectionReason;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "reviewed_by_tour_manager_profile_id")
    private UUID reviewedByTourManagerProfileId;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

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

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public BookingVersion getBookingVersion() {
        return bookingVersion;
    }

    public void setBookingVersion(BookingVersion bookingVersion) {
        this.bookingVersion = bookingVersion;
    }

    public ContractTemplate getContractTemplate() {
        return contractTemplate;
    }

    public void setContractTemplate(ContractTemplate contractTemplate) {
        this.contractTemplate = contractTemplate;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public UUID getSignedDocumentId() {
        return signedDocumentId;
    }

    public void setSignedDocumentId(UUID signedDocumentId) {
        this.signedDocumentId = signedDocumentId;
    }

    public ContractStatus getStatus() {
        return status;
    }

    public void setStatus(ContractStatus status) {
        this.status = status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(Instant submittedAt) {
        this.submittedAt = submittedAt;
    }

    public UUID getReviewedByTourManagerProfileId() {
        return reviewedByTourManagerProfileId;
    }

    public void setReviewedByTourManagerProfileId(UUID reviewedByTourManagerProfileId) {
        this.reviewedByTourManagerProfileId = reviewedByTourManagerProfileId;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(Instant reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
