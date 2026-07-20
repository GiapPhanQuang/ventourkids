package com.ventourkids.features.identity.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.redis.core.RedisHash;
import org.springframework.data.redis.core.TimeToLive;
import org.springframework.data.redis.core.index.Indexed;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Registration revision session — stored in Redis (migrated from PostgreSQL table).
 * TTL is set to 2 hours; sessions older than that are expired automatically by Redis.
 */
@RedisHash("revision_sessions")
public class RegistrationRevisionSession {

    @Id
    private UUID id;

    @Indexed
    private UUID requestId;

    @Indexed
    private String phone;

    private String otpCodeHash;
    private String revisionTokenHash;
    private Instant otpExpiresAt;
    private Instant tokenExpiresAt;
    private Instant consumedAt;
    private Instant createdAt = Instant.now();

    @TimeToLive(unit = TimeUnit.HOURS)
    private long ttl = 2L;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getRequestId() { return requestId; }
    public void setRequestId(UUID requestId) { this.requestId = requestId; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getOtpCodeHash() { return otpCodeHash; }
    public void setOtpCodeHash(String otpCodeHash) { this.otpCodeHash = otpCodeHash; }

    public String getRevisionTokenHash() { return revisionTokenHash; }
    public void setRevisionTokenHash(String revisionTokenHash) { this.revisionTokenHash = revisionTokenHash; }

    public Instant getOtpExpiresAt() { return otpExpiresAt; }
    public void setOtpExpiresAt(Instant otpExpiresAt) { this.otpExpiresAt = otpExpiresAt; }

    public Instant getTokenExpiresAt() { return tokenExpiresAt; }
    public void setTokenExpiresAt(Instant tokenExpiresAt) { this.tokenExpiresAt = tokenExpiresAt; }

    public Instant getConsumedAt() { return consumedAt; }
    public void setConsumedAt(Instant consumedAt) { this.consumedAt = consumedAt; }

    public Instant getCreatedAt() { return createdAt; }
}
