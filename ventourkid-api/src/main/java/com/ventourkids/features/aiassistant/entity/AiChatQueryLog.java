package com.ventourkids.features.aiassistant.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Legacy AI chat query log — table dropped. Writers now use
 * {@link com.ventourkids.features.identity.entity.AuditLog} with domain=AI.
 * Stub retained for compile compatibility.
 */
public class AiChatQueryLog {

    private UUID id;
    private UUID accountId;
    private String clientIp;
    private String questionPreview;
    private String responseType;
    private boolean grounded;
    private int latencyMs;
    private String toolCode;
    private Instant createdAt;

    public UUID getId() { return id; }
    public UUID getAccountId() { return accountId; }
    public void setAccountId(UUID accountId) { this.accountId = accountId; }
    public String getClientIp() { return clientIp; }
    public void setClientIp(String clientIp) { this.clientIp = clientIp; }
    public String getQuestionPreview() { return questionPreview; }
    public void setQuestionPreview(String questionPreview) { this.questionPreview = questionPreview; }
    public String getResponseType() { return responseType; }
    public void setResponseType(String responseType) { this.responseType = responseType; }
    public boolean isGrounded() { return grounded; }
    public void setGrounded(boolean grounded) { this.grounded = grounded; }
    public int getLatencyMs() { return latencyMs; }
    public void setLatencyMs(int latencyMs) { this.latencyMs = latencyMs; }
    public String getToolCode() { return toolCode; }
    public void setToolCode(String toolCode) { this.toolCode = toolCode; }
    public Instant getCreatedAt() { return createdAt; }
}
