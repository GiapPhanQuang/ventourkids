package com.ventourkids.features.aiassistant.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_chat_query_log")
public class AiChatQueryLog {
    @Id
    private UUID id;

    @Column(name = "account_id")
    private UUID accountId;

    @Column(name = "client_ip", length = 64)
    private String clientIp;

    @Column(name = "question_preview", nullable = false, length = 200)
    private String questionPreview;

    @Column(name = "response_type", nullable = false, length = 32)
    private String responseType;

    @Column(nullable = false)
    private boolean grounded;

    @Column(name = "latency_ms", nullable = false)
    private int latencyMs;

    @Column(name = "tool_code", length = 64)
    private String toolCode;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void setAccountId(UUID accountId) {
        this.accountId = accountId;
    }

    public void setClientIp(String clientIp) {
        this.clientIp = clientIp;
    }

    public void setQuestionPreview(String questionPreview) {
        this.questionPreview = questionPreview;
    }

    public void setResponseType(String responseType) {
        this.responseType = responseType;
    }

    public void setGrounded(boolean grounded) {
        this.grounded = grounded;
    }

    public void setLatencyMs(int latencyMs) {
        this.latencyMs = latencyMs;
    }

    public void setToolCode(String toolCode) {
        this.toolCode = toolCode;
    }
}
