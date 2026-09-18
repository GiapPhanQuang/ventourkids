package com.ventourkids.features.authorization.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Immutable school-managed authorization record (BR-23/24/29). Changes create a new row
 * and mark the previous active row superseded.
 */
@Entity
@Table(name = "authorization_records")
public class AuthorizationRecord {

    public static final String CHANNEL_SCHOOL_ONLINE = "SCHOOL_ONLINE";
    public static final String CHANNEL_PHONE_PROXY = "PHONE_PROXY";
    public static final String CHANNEL_PARENT_ONLINE = "PARENT_ONLINE";
    /** Auto FACE decline after parent_consent_package.deadlineAt with no response. */
    public static final String CHANNEL_DEADLINE_TIMEOUT = "DEADLINE_TIMEOUT";

    @Id
    private UUID id;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    @Column(name = "roster_student_id", nullable = false)
    private UUID rosterStudentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 40)
    private AuthorizationScope scope;

    @Column(name = "authorized", nullable = false)
    private boolean authorized;

    @Column(name = "confirmation_channel", nullable = false, length = 32)
    private String confirmationChannel;

    @Column(name = "confirmation_note")
    private String confirmationNote;

    @Column(name = "reason")
    private String reason;

    @Column(name = "evidence_document_id")
    private UUID evidenceDocumentId;

    @Column(name = "confirmed_by")
    private UUID confirmedBy;

    @Column(name = "confirmed_at", nullable = false)
    private Instant confirmedAt;

    @Column(name = "superseded_at")
    private Instant supersededAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Immutable, non-secret evidence for a parent online consent decision. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "consent_proof", columnDefinition = "jsonb")
    private Map<String, Object> consentProof;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (confirmedAt == null) {
            confirmedAt = now;
        }
        if (createdAt == null) {
            createdAt = now;
        }
        // DB column is NOT NULL; Hibernate inserts null explicitly if unset (skips DEFAULT '{}').
        if (consentProof == null) {
            consentProof = Map.of();
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getOperationPlanId() {
        return operationPlanId;
    }

    public void setOperationPlanId(UUID operationPlanId) {
        this.operationPlanId = operationPlanId;
    }

    public UUID getRosterStudentId() {
        return rosterStudentId;
    }

    public void setRosterStudentId(UUID rosterStudentId) {
        this.rosterStudentId = rosterStudentId;
    }

    public AuthorizationScope getScope() {
        return scope;
    }

    public void setScope(AuthorizationScope scope) {
        this.scope = scope;
    }

    public boolean isAuthorized() {
        return authorized;
    }

    public void setAuthorized(boolean authorized) {
        this.authorized = authorized;
    }

    public String getConfirmationChannel() {
        return confirmationChannel;
    }

    public void setConfirmationChannel(String confirmationChannel) {
        this.confirmationChannel = confirmationChannel;
    }

    public String getConfirmationNote() {
        return confirmationNote;
    }

    public void setConfirmationNote(String confirmationNote) {
        this.confirmationNote = confirmationNote;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public UUID getEvidenceDocumentId() {
        return evidenceDocumentId;
    }

    public void setEvidenceDocumentId(UUID evidenceDocumentId) {
        this.evidenceDocumentId = evidenceDocumentId;
    }

    public UUID getConfirmedBy() {
        return confirmedBy;
    }

    public void setConfirmedBy(UUID confirmedBy) {
        this.confirmedBy = confirmedBy;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public void setConfirmedAt(Instant confirmedAt) {
        this.confirmedAt = confirmedAt;
    }

    public Instant getSupersededAt() {
        return supersededAt;
    }

    public void setSupersededAt(Instant supersededAt) {
        this.supersededAt = supersededAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Map<String, Object> getConsentProof() {
        return consentProof;
    }

    public void setConsentProof(Map<String, Object> consentProof) {
        this.consentProof = consentProof;
    }
}
