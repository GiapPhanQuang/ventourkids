package com.ventourkids.features.roster.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "parent_child_links")
public class ParentChildLink {
    @Id
    private UUID id;

    @Column(name = "parent_profile_id", nullable = false)
    private UUID parentProfileId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "student_display_name", nullable = false, length = 150)
    private String studentDisplayName;

    @Column(nullable = false, length = 32)
    private String status = "VERIFIED";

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

    public UUID getParentProfileId() {
        return parentProfileId;
    }

    public void setParentProfileId(UUID parentProfileId) {
        this.parentProfileId = parentProfileId;
    }

    public UUID getStudentId() {
        return studentId;
    }

    public void setStudentId(UUID studentId) {
        this.studentId = studentId;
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
}
