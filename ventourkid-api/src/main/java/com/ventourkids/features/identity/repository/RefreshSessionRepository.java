package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.RefreshSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, UUID> {
    Optional<RefreshSession> findByRefreshTokenHash(String refreshTokenHash);

    List<RefreshSession> findByAccount(Account account);
}
