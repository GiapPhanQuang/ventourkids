package com.ventourkids.features.identity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Audit record for when a school is merged into another.
 */
@Entity
@Table(name = "school_merge_records")
public class SchoolMergeRecord {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_school_id", nullable = false)
    private School sourceSchool;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_school_id", nullable = false)
    private School targetSchool;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "merged_by_account_id", nullable = false)
    private Account mergedByAccount;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(name = "merged_at", nullable = false)
    private Instant mergedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (mergedAt == null) {
            mergedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public School getSourceSchool() {
        return sourceSchool;
    }

    public void setSourceSchool(School sourceSchool) {
        this.sourceSchool = sourceSchool;
    }

    public School getTargetSchool() {
        return targetSchool;
    }

    public void setTargetSchool(School targetSchool) {
        this.targetSchool = targetSchool;
    }

    public Account getMergedByAccount() {
        return mergedByAccount;
    }

    public void setMergedByAccount(Account mergedByAccount) {
        this.mergedByAccount = mergedByAccount;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Instant getMergedAt() {
        return mergedAt;
    }

    public void setMergedAt(Instant mergedAt) {
        this.mergedAt = mergedAt;
    }
}
