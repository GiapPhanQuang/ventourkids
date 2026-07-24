package com.ventourkids.features.media.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Legacy media audit event — table dropped. Writers now use {@link com.ventourkids.features.identity.entity.AuditLog}
 * with domain=MEDIA. Stub retained for compile compatibility.
 */
public class MediaAuditEvent {

    private UUID id;
    private UUID mediaId;
    private UUID actorAccountId;
    private String action;
    private String detail;
    private Instant createdAt;

    public UUID getId() { return id; }
    public UUID getMediaId() { return mediaId; }
    public UUID getActorAccountId() { return actorAccountId; }
    public String getAction() { return action; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
    public void setMediaId(UUID mediaId) { this.mediaId = mediaId; }
    public void setActorAccountId(UUID actorAccountId) { this.actorAccountId = actorAccountId; }
    public void setAction(String action) { this.action = action; }
    public void setDetail(String detail) { this.detail = detail; }
}
