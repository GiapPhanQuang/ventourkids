package com.ventourkids.features.parent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Represents a parent/field-adult invitation token stored in {@code parent_invitations}.
 * <p>
 * Only the SHA-256 hash of the raw 32-byte URL-safe Base64 token is persisted.
 * The raw token is sent via SMS and never stored.
 * </p>
 */
@Entity
@Table(name = "parent_invitations")
public class ParentInvitation {

    public static final String STATUS_PENDING  = "PENDING";
    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_EXPIRED  = "EXPIRED";
    public static final String STATUS_REVOKED  = "REVOKED";

    public static final String KIND_GUARDIAN   = "GUARDIAN";
    public static final String KIND_FIELD_ADULT = "FIELD_ADULT";

    @Id
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "parent_profile_id", nullable = false)
    private UUID parentProfileId;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    /** GUARDIAN (Track A) or FIELD_ADULT (Track B). */
    @Column(name = "invite_kind", nullable = false, length = 20)
    private String inviteKind = KIND_GUARDIAN;

    /** SHA-256 hash of the raw URL-safe token. Raw token is never stored. */
    @Column(name = "token_hash", nullable = false, length = 128)
    private String tokenHash;

    @Column(name = "status", nullable = false, length = 32)
    private String status = STATUS_PENDING;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "invited_by_account_id", nullable = false)
    private UUID invitedByAccountId;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    @Column(name = "send_count", nullable = false)
    private int sendCount = 1;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    // --- Getters & Setters ---

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getAccountId() { return accountId; }
    public void setAccountId(UUID accountId) { this.accountId = accountId; }

    public UUID getParentProfileId() { return parentProfileId; }
    public void setParentProfileId(UUID parentProfileId) { this.parentProfileId = parentProfileId; }

    public UUID getOperationPlanId() { return operationPlanId; }
    public void setOperationPlanId(UUID operationPlanId) { this.operationPlanId = operationPlanId; }

    public String getInviteKind() { return inviteKind; }
    public void setInviteKind(String inviteKind) { this.inviteKind = inviteKind; }

    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }

    public Instant getUsedAt() { return usedAt; }
    public void setUsedAt(Instant usedAt) { this.usedAt = usedAt; }

    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }

    public UUID getInvitedByAccountId() { return invitedByAccountId; }
    public void setInvitedByAccountId(UUID invitedByAccountId) { this.invitedByAccountId = invitedByAccountId; }

    public Instant getLastSentAt() { return lastSentAt; }
    public void setLastSentAt(Instant lastSentAt) { this.lastSentAt = lastSentAt; }

    public int getSendCount() { return sendCount; }
    public void setSendCount(int sendCount) { this.sendCount = sendCount; }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    /** Convenience: is this invitation still valid (PENDING and not expired)? */
    public boolean isPendingAndValid() {
        return STATUS_PENDING.equals(status) && Instant.now().isBefore(expiresAt);
    }
}
