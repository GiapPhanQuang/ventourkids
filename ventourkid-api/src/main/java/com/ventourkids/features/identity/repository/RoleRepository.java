package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository for role definitions used by dynamic authorization.
 */
public interface RoleRepository extends JpaRepository<Role, UUID> {
    /**
     * Finds a role by its stable authorization code.
     *
     * @param code the role code
     * @return the matching role, if present
     */
    Optional<Role> findByCode(String code);
}
