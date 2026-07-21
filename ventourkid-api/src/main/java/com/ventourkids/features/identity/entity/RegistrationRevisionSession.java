package com.ventourkids.features.identity.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Registration revision session — stored in Redis (table {@code registration_revision_sessions} dropped).
 * TTL is applied by {@link com.ventourkids.features.identity.repository.RegistrationRevisionSessionRepository}.
 */
public class RegistrationRevisionSession {

    private UUID id;
    private UUID requestId;
    private String phone;
    private String otpCodeHash;
    private String revisionTokenHash;
    private Instant otpExpiresAt;
    private Instant tokenExpiresAt;
    private Instant consumedAt;
    private Instant createdAt = Instant.now();
    /** Hours of Redis TTL (default 2). */
    private long ttlHours = 2L;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public void setRequestId(UUID requestId) {
        this.requestId = requestId;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getOtpCodeHash() {
        return otpCodeHash;
    }

    public void setOtpCodeHash(String otpCodeHash) {
        this.otpCodeHash = otpCodeHash;
    }

    public String getRevisionTokenHash() {
        return revisionTokenHash;
    }

    public void setRevisionTokenHash(String revisionTokenHash) {
        this.revisionTokenHash = revisionTokenHash;
    }

    public Instant getOtpExpiresAt() {
        return otpExpiresAt;
    }

    public void setOtpExpiresAt(Instant otpExpiresAt) {
        this.otpExpiresAt = otpExpiresAt;
    }

    public Instant getTokenExpiresAt() {
        return tokenExpiresAt;
    }

    public void setTokenExpiresAt(Instant tokenExpiresAt) {
        this.tokenExpiresAt = tokenExpiresAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    public void setConsumedAt(Instant consumedAt) {
        this.consumedAt = consumedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public long getTtlHours() {
        return ttlHours;
    }

    public void setTtlHours(long ttlHours) {
        this.ttlHours = ttlHours;
    }
}
