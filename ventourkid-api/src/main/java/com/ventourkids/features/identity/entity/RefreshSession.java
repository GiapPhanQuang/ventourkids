package com.ventourkids.features.identity.entity;

import java.time.Instant;
import java.util.UUID;

/**
 * Refresh session — table {@code refresh_sessions} dropped. Sessions are now
 * stored entirely in Redis via {@link com.ventourkids.features.identity.service.RefreshTokenService}.
 * Stub retained for compile compatibility with AdminManagementService session view.
 */
public class RefreshSession {

    private UUID id;
    private Account account;
    private String refreshTokenHash;
    private String deviceId;
    private String ipAddress;
    private String userAgent;
    private Instant revokedAt;
    private Instant expiresAt;
    private Instant createdAt;
    private UUID rotatedFromSessionId;

    public boolean isActive() {
        return revokedAt == null && expiresAt != null && expiresAt.isAfter(Instant.now());
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Account getAccount() { return account; }
    public void setAccount(Account account) { this.account = account; }

    public String getRefreshTokenHash() { return refreshTokenHash; }
    public void setRefreshTokenHash(String refreshTokenHash) { this.refreshTokenHash = refreshTokenHash; }

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }

    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }

    public String getUserAgent() { return userAgent; }
    public void setUserAgent(String userAgent) { this.userAgent = userAgent; }

    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }

    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }

    public Instant getCreatedAt() { return createdAt; }

    public UUID getRotatedFromSessionId() { return rotatedFromSessionId; }
    public void setRotatedFromSessionId(UUID rotatedFromSessionId) { this.rotatedFromSessionId = rotatedFromSessionId; }
}
