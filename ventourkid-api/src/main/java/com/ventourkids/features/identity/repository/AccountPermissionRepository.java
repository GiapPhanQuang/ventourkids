package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.RolePermissionAssignment;
import com.ventourkids.features.identity.entity.RolePermissionId;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Read-only repository for resolving effective account permissions.
 */
public interface AccountPermissionRepository extends Repository<RolePermissionAssignment, RolePermissionId> {
    /**
     * Returns all permission codes granted through the account's assigned roles.
     *
     * @param accountId the account whose permissions should be resolved
     * @return sorted, distinct permission codes
     */
    @Query(value = """
            SELECT DISTINCT p.code
            FROM account_roles ar
            JOIN role_permissions rp ON rp.role_id = ar.role_id
            JOIN permissions p ON p.id = rp.permission_id
            WHERE ar.account_id = :accountId
            ORDER BY p.code
            """, nativeQuery = true)
    List<String> findPermissionCodesByAccountId(@Param("accountId") UUID accountId);
}
