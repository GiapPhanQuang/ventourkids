package com.ventourkids.features.roster.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * PII-free audit event for roster import and retention workflows.
 */
@Entity
@Table(name = "roster_audit_events")
public class RosterAuditEvent {
    @Id
    private UUID id;

    @Column(name = "batch_id")
    private UUID batchId;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "school_id", nullable = false)
    private UUID schoolId;

    @Column(name = "actor_account_id")
    private UUID actorAccountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 64)
    private RosterAuditAction action;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RosterImportStatus status;

    @Column(name = "total_rows", nullable = false)
    private int totalRows;

    @Column(name = "success_rows", nullable = false)
    private int successRows;

    @Column(name = "failed_rows", nullable = false)
    private int failedRows;

    @Column(name = "reason_code", length = 80)
    private String reasonCode;

    @Column(nullable = false)
    private String metadata = "{}";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected RosterAuditEvent() {
    }

    public RosterAuditEvent(UUID batchId, UUID bookingId, UUID schoolId, UUID actorAccountId,
                            RosterAuditAction action, RosterImportStatus status, int totalRows,
                            int successRows, int failedRows, String reasonCode, String metadata) {
        this.id = UUID.randomUUID();
        this.batchId = batchId;
        this.bookingId = bookingId;
        this.schoolId = schoolId;
        this.actorAccountId = actorAccountId;
        this.action = action;
        this.status = status;
        this.totalRows = totalRows;
        this.successRows = successRows;
        this.failedRows = failedRows;
        this.reasonCode = reasonCode;
        this.metadata = metadata == null || metadata.isBlank() ? "{}" : metadata;
    }
}
