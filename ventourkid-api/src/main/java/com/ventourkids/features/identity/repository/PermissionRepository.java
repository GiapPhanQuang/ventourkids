package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.Permission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository for permission definitions used by dynamic authorization (ADR-05).
 */
public interface PermissionRepository extends JpaRepository<Permission, UUID> {
    /**
     * Finds a permission by its stable authorization code.
     *
     * @param code the permission code
     * @return the matching permission, if present
     */
    Optional<Permission> findByCode(String code);
}
