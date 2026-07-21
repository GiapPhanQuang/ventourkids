package com.ventourkids.features.identity.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Legacy account audit event — table dropped. Writers now use {@link AuditLog} with domain=ACCOUNT.
 * Stub retained for compile compatibility.
 */
public class AccountAuditEvent {

    private UUID id;
    private UUID actorAccountId;
    private UUID targetAccountId;
    private String action;
    private String reason;
    private Instant createdAt;

    public UUID getId() { return id; }
    public UUID getActorAccountId() { return actorAccountId; }
    public UUID getTargetAccountId() { return targetAccountId; }
    public String getAction() { return action; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
    public void setActorAccountId(UUID actorAccountId) { this.actorAccountId = actorAccountId; }
    public void setTargetAccountId(UUID targetAccountId) { this.targetAccountId = targetAccountId; }
    public void setAction(String action) { this.action = action; }
    public void setReason(String reason) { this.reason = reason; }
}
