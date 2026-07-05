package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.RolePermissionAssignment;
import com.ventourkids.features.identity.entity.RolePermissionId;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for role-permission grants (table {@code role_permissions}), used by the
 * idempotent catalog permission seeder (ADR-05).
 */
public interface RolePermissionAssignmentRepository extends JpaRepository<RolePermissionAssignment, RolePermissionId> {
}
