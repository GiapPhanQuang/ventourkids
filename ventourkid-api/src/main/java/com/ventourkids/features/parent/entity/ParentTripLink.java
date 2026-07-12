package com.ventourkids.features.parent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "parent_trip_links")
public class ParentTripLink {
    @Id
    private UUID id;

    @Column(name = "parent_profile_id", nullable = false)
    private UUID parentProfileId;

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
        if (linkedAt == null) {
            linkedAt = now;
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }
}
