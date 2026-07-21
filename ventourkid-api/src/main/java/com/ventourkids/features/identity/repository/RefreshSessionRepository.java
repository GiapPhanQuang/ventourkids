package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.RefreshSession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stub repository — refresh_sessions table dropped; sessions live in Redis.
 * All write/query methods are no-ops that return safe empty results. The admin
 * session list view is deferred until a Redis-backed session projection is
 * implemented.
 */
@Repository
public class RefreshSessionRepository {

    public long countActive(Instant now) {
        return 0L;
    }

    public Optional<RefreshSession> findById(UUID id) {
        return Optional.empty();
    }

    public Optional<RefreshSession> findByRefreshTokenHash(String refreshTokenHash) {
        return Optional.empty();
    }

    public Page<RefreshSession> findAll(Specification<RefreshSession> spec, Pageable pageable) {
        return new PageImpl<>(List.of(), pageable, 0L);
    }

    public RefreshSession save(RefreshSession session) {
        return session;
    }

    public void deleteByAccount(Account account) {
        // no-op — Redis handles session lifecycle
    }
}
