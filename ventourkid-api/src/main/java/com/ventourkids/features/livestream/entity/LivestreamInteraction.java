package com.ventourkids.features.livestream.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Legacy livestream interaction entity — table dropped. Interactions now stored as JSONB on
 * {@code livestream_sessions.interactions}. Stub retained for compile compatibility.
 */
public class LivestreamInteraction {

    private UUID id;
    private LivestreamSession session;
    private UUID userId;
    private String senderName;
    private String senderRole;
    private InteractionType type;
    private String payload;
    private Instant createdAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public LivestreamSession getSession() { return session; }
    public void setSession(LivestreamSession session) { this.session = session; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getSenderRole() { return senderRole; }
    public void setSenderRole(String senderRole) { this.senderRole = senderRole; }
    public InteractionType getType() { return type; }
    public void setType(InteractionType type) { this.type = type; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
