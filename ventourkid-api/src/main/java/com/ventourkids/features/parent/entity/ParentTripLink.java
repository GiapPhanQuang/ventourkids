package com.ventourkids.features.parent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "parent_links")
@SQLRestriction("link_type = 'TRIP'")
public class ParentTripLink {
    @Id
    private UUID id;

    @Column(name = "link_type", nullable = false, length = 20)
    private String linkType = "TRIP";

    @Column(name = "parent_profile_id", nullable = false)
    private UUID parentProfileId;

    /**
     * Alternate identity link — some raw-SQL access paths (incident/livestream ACL) match by
     * account id directly instead of resolving a parent_profile row first. Nullable; not written
     * by this app's own link-creation flow (only parentProfileId is), but must be read to match
     * legacy/other-writer rows. Added 2026-08-14 (raw-SQL-to-repository migration, Phase 1).
     */
    @Column(name = "parent_user_id")
    private UUID parentUserId;

    @Column(name = "operation_plan_id", nullable = false)
    private UUID operationPlanId;

    @Column(name = "roster_student_id", nullable = false)
    private UUID rosterStudentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ParentTripLinkStatus status = ParentTripLinkStatus.ACTIVE;

    @Column(name = "guardian_name", length = 160)
    private String guardianName;

    @Column(length = 80)
    private String relationship;

    @Column(name = "contact_phone", length = 32)
    private String contactPhone;

    @Column(length = 500)
    private String note;

    @Column(name = "linked_at", nullable = false)
    private Instant linkedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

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
        linkType = "TRIP";
        if (linkedAt == null) {
            linkedAt = now;
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
        linkType = "TRIP";
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getParentProfileId() {
        return parentProfileId;
    }

    public void setParentProfileId(UUID parentProfileId) {
        this.parentProfileId = parentProfileId;
    }

    public UUID getParentUserId() {
        return parentUserId;
    }

    public void setParentUserId(UUID parentUserId) {
        this.parentUserId = parentUserId;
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

    public ParentTripLinkStatus getStatus() {
        return status;
    }

    public void setStatus(ParentTripLinkStatus status) {
        this.status = status;
    }

    public String getGuardianName() {
        return guardianName;
    }

    public void setGuardianName(String guardianName) {
        this.guardianName = guardianName;
    }

    public String getRelationship() {
        return relationship;
    }

    public void setRelationship(String relationship) {
        this.relationship = relationship;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public Instant getLinkedAt() {
        return linkedAt;
    }

    public void setLinkedAt(Instant linkedAt) {
        this.linkedAt = linkedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
