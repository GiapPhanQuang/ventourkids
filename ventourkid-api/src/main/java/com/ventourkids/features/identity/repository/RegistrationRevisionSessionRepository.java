package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.RegistrationRevisionSession;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Redis-backed repository for registration revision sessions.
 * Sessions are stored in Redis with a 2-hour TTL.
 */
@Repository
public interface RegistrationRevisionSessionRepository extends CrudRepository<RegistrationRevisionSession, UUID> {
    Optional<RegistrationRevisionSession> findByPhone(String phone);
    Optional<RegistrationRevisionSession> findByRequestId(UUID requestId);
}
