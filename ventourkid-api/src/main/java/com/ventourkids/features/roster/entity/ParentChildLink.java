package com.ventourkids.features.roster.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "parent_links")
@SQLRestriction("link_type = 'CHILD'")
public class ParentChildLink {
    @Id
    private UUID id;

    @Column(name = "link_type", nullable = false, length = 20)
    private String linkType = "CHILD";

    @Column(name = "parent_profile_id")
    private UUID parentProfileId;

    @Column(name = "parent_user_id")
    private UUID parentUserId;

    @Column(name = "student_id")
    private UUID studentId;

    @Column(name = "school_id")
    private UUID schoolId;

    @Column(name = "student_display_name", length = 150)
    private String studentDisplayName;

    @Column(length = 32)
    private String status = "VERIFIED";

    @Column(name = "link_status", length = 20)
    private String linkStatus = "ACTIVE";

    @Column(name = "guardian_name", length = 160)
    private String guardianName;

    @Column(length = 80)
    private String relationship;

    @Column(name = "contact_phone", length = 40)
    private String contactPhone;

    @Column(columnDefinition = "text")
    private String note;

    @Column(name = "linked_at")
    private Instant linkedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_reason", columnDefinition = "text")
    private String revokedReason;

    @Column(name = "verified_by_system")
    private Boolean verifiedBySystem;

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
        linkType = "CHILD";
        if (linkedAt == null) {
            linkedAt = now;
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
        linkType = "CHILD";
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

    public UUID getStudentId() {
        return studentId;
    }

    public void setStudentId(UUID studentId) {
        this.studentId = studentId;
    }

    public UUID getSchoolId() {
        return schoolId;
    }

    public void setSchoolId(UUID schoolId) {
        this.schoolId = schoolId;
    }

    public String getStudentDisplayName() {
        return studentDisplayName;
    }

    public void setStudentDisplayName(String studentDisplayName) {
        this.studentDisplayName = studentDisplayName;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getLinkStatus() {
        return linkStatus;
    }

    public void setLinkStatus(String linkStatus) {
        this.linkStatus = linkStatus;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
