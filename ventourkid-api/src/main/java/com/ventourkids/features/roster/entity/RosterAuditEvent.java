package com.ventourkids.features.roster.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Legacy roster audit event — table dropped. Writers now use {@link com.ventourkids.features.identity.entity.AuditLog}
 * with domain=ROSTER. Stub retained for compile compatibility.
 */
public class RosterAuditEvent {

    private UUID id;
    private UUID batchId;
    private UUID bookingId;
    private UUID schoolId;
    private UUID actorAccountId;
    private RosterAuditAction action;
    private RosterImportStatus status;
    private int totalRows;
    private int successRows;
    private int failedRows;
    private String reasonCode;
    private String metadata = "{}";
    private Instant createdAt = Instant.now();

    protected RosterAuditEvent() {}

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

    public UUID getId() { return id; }
    public UUID getBatchId() { return batchId; }
    public UUID getBookingId() { return bookingId; }
    public UUID getSchoolId() { return schoolId; }
    public UUID getActorAccountId() { return actorAccountId; }
    public RosterAuditAction getAction() { return action; }
    public RosterImportStatus getStatus() { return status; }
    public int getTotalRows() { return totalRows; }
    public int getSuccessRows() { return successRows; }
    public int getFailedRows() { return failedRows; }
    public String getReasonCode() { return reasonCode; }
    public String getMetadata() { return metadata; }
    public Instant getCreatedAt() { return createdAt; }
}
