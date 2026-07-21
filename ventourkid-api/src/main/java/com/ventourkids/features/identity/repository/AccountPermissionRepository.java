package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.Role;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Read-only repository for resolving effective account permissions from roles.permissions jsonb.
 */
public interface AccountPermissionRepository extends Repository<Role, UUID> {
    @Query(value = """
            SELECT DISTINCT perm
            FROM account_roles ar
            JOIN roles r ON r.id = ar.role_id
            CROSS JOIN LATERAL jsonb_array_elements_text(COALESCE(r.permissions, '[]'::jsonb)) AS perm
            WHERE ar.account_id = :accountId
            ORDER BY perm
            """, nativeQuery = true)
    List<String> findPermissionCodesByAccountId(@Param("accountId") UUID accountId);
}
