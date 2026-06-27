package com.ventourkids.features.identity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/**
 * Registration request for a school representative.
 */
@Entity
@Table(name = "school_representative_registration_requests")
public class SchoolRepresentativeRegistrationRequest {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id", nullable = false)
    private SchoolRepresentativeProfile profile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_id", nullable = false)
    private School school;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proof_document_id", nullable = false)
    private DocumentMetadata proofDocument;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private RegistrationRequestStatus status = RegistrationRequestStatus.PENDING_PHONE_VERIFICATION;

    @Column(name = "reviewed_by_account_id")
    private UUID reviewedByAccountId;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "revision_reason", length = 1000)
    private String revisionReason;

    @Column(name = "final_rejection_reason", length = 1000)
    private String finalRejectionReason;

    @Column(name = "revision_count", nullable = false)
    private int revisionCount = 0;

    @Column(name = "last_revision_requested_at")
    private Instant lastRevisionRequestedAt;

    @Column(name = "last_revision_email_sent_at")
    private Instant lastRevisionEmailSentAt;

    @Column(name = "last_resubmitted_at")
    private Instant lastResubmittedAt;

    @Column(name = "duplicate_review_required", nullable = false)
    private boolean duplicateReviewRequired = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_school_id")
    private School candidateSchool;

    @Version
    @Column(nullable = false)
    private Long version;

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
        if (status == null) {
            status = RegistrationRequestStatus.PENDING_PHONE_VERIFICATION;
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    // Getters and Setters

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Account getAccount() { return account; }
    public void setAccount(Account account) { this.account = account; }
    public SchoolRepresentativeProfile getProfile() { return profile; }
    public void setProfile(SchoolRepresentativeProfile profile) { this.profile = profile; }
    public School getSchool() { return school; }
    public void setSchool(School school) { this.school = school; }
    public DocumentMetadata getProofDocument() { return proofDocument; }
    public void setProofDocument(DocumentMetadata proofDocument) { this.proofDocument = proofDocument; }
    public RegistrationRequestStatus getStatus() { return status; }
    public void setStatus(RegistrationRequestStatus status) { this.status = status; }
    public UUID getReviewedByAccountId() { return reviewedByAccountId; }
    public void setReviewedByAccountId(UUID reviewedByAccountId) { this.reviewedByAccountId = reviewedByAccountId; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getRevisionReason() { return revisionReason; }
    public void setRevisionReason(String revisionReason) { this.revisionReason = revisionReason; }
    public String getFinalRejectionReason() { return finalRejectionReason; }
    public void setFinalRejectionReason(String finalRejectionReason) { this.finalRejectionReason = finalRejectionReason; }
    public int getRevisionCount() { return revisionCount; }
    public void setRevisionCount(int revisionCount) { this.revisionCount = revisionCount; }
    public Instant getLastRevisionRequestedAt() { return lastRevisionRequestedAt; }
    public void setLastRevisionRequestedAt(Instant lastRevisionRequestedAt) { this.lastRevisionRequestedAt = lastRevisionRequestedAt; }
    public Instant getLastRevisionEmailSentAt() { return lastRevisionEmailSentAt; }
    public void setLastRevisionEmailSentAt(Instant lastRevisionEmailSentAt) { this.lastRevisionEmailSentAt = lastRevisionEmailSentAt; }
    public Instant getLastResubmittedAt() { return lastResubmittedAt; }
    public void setLastResubmittedAt(Instant lastResubmittedAt) { this.lastResubmittedAt = lastResubmittedAt; }
    public boolean isDuplicateReviewRequired() { return duplicateReviewRequired; }
    public void setDuplicateReviewRequired(boolean duplicateReviewRequired) { this.duplicateReviewRequired = duplicateReviewRequired; }
    public School getCandidateSchool() { return candidateSchool; }
    public void setCandidateSchool(School candidateSchool) { this.candidateSchool = candidateSchool; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
