package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.RefreshSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository interface for managing RefreshSession entities.
 */
public interface RefreshSessionRepository extends JpaRepository<RefreshSession, UUID> {
    /**
     * Finds a refresh session by its hashed refresh token.
     *
     * @param refreshTokenHash the hashed refresh token to search for
     * @return an Optional containing the found refresh session, or empty if not
     *         found
     */
    Optional<RefreshSession> findByRefreshTokenHash(String refreshTokenHash);

    List<RefreshSession> findByAccount(Account account);
}
