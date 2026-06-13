package com.ktbms.iam.domain.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Persisted refresh session. ADR-001: refresh token stored as hash only.
 * Sessions are revoked on lock/anonymize (ADR-002).
 */
@Entity
@Table(
    name = "user_sessions",
    indexes = {
        @Index(name = "idx_user_sessions_user_revoked", columnList = "user_id, revoked_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * SHA-256(refreshToken + pepper). Never store the raw refresh token.
     * ADR-001: plaintext refresh token MUST NOT be persisted.
     */
    @Column(name = "refresh_token_hash", nullable = false)
    private String refreshTokenHash;

    @Column(name = "device_info")
    private String deviceInfo;

    /** Hashed IP to enable abuse detection without storing raw IP. */
    @Column(name = "ip_hash")
    private String ipHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Populated when session is revoked (lock, logout, anonymize). */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoked_reason")
    private String revokedReason;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    /** Helper: session is still usable. */
    public boolean isValid() {
        return revokedAt == null && Instant.now().isBefore(expiresAt);
    }
}
