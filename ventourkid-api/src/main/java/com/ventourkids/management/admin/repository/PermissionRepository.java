package com.ventourkids.management.admin.repository;

import com.ventourkids.features.identity.entity.Permission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PermissionRepository extends JpaRepository<Permission, UUID> {
    List<Permission> findByIdIn(Collection<UUID> ids);

    Optional<Permission> findByCode(String code);
}
