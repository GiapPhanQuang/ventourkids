package com.ktbms.iam.repository;

import com.ktbms.iam.domain.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** UserSession data access — ADR-001: refresh token persisted as hash only. */
@Repository
public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

    /** Lookup a valid (non-revoked, non-expired) session by refresh token hash. */
    Optional<UserSession> findByRefreshTokenHashAndRevokedAtIsNullAndExpiresAtAfter(
        String refreshTokenHash, Instant now);

    /** UC-AUTH-03: bulk revoke all active sessions when account is locked. */
    @Modifying
    @Query("""
        UPDATE UserSession s SET
            s.revokedAt     = :revokedAt,
            s.revokedReason = :reason
        WHERE s.user.id = :userId AND s.revokedAt IS NULL
        """)
    int revokeAllByUserId(@Param("userId") UUID userId, @Param("reason") String reason, @Param("revokedAt") Instant revokedAt);

    /** Count active sessions (for audit payload). */
    @Query("""
        SELECT COUNT(s) FROM UserSession s
        WHERE s.user.id = :userId AND s.revokedAt IS NULL AND s.expiresAt > CURRENT_TIMESTAMP
        """)
    long countActiveByUserId(@Param("userId") UUID userId);
}
