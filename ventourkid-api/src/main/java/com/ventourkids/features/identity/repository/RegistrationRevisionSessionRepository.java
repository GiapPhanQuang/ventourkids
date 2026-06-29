package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.RegistrationRevisionSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface RegistrationRevisionSessionRepository extends JpaRepository<RegistrationRevisionSession, UUID> {
    Optional<RegistrationRevisionSession> findByPhone(String phone);
    Optional<RegistrationRevisionSession> findByRequestId(UUID requestId);
}
