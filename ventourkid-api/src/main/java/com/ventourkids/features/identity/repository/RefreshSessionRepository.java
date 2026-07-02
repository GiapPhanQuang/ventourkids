package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.RefreshSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository interface for managing RefreshSession entities.
 */
public interface RefreshSessionRepository extends JpaRepository<RefreshSession, UUID>, JpaSpecificationExecutor<RefreshSession> {
    @Query("SELECT COUNT(s) FROM RefreshSession s WHERE s.revokedAt IS NULL AND s.expiresAt > :now")
    long countActive(@Param("now") Instant now);

    /**
     * Finds a refresh session by its hashed refresh token.
     *
     * @param refreshTokenHash the hashed refresh token to search for
     * @return an Optional containing the found refresh session, or empty if not
     *         found
     */
    Optional<RefreshSession> findByRefreshTokenHash(String refreshTokenHash);

    /**
     * Deletes all refresh sessions associated with the specified account.
     *
     * @param account the account whose refresh sessions should be deleted
     */
    void deleteByAccount(Account account);
}
