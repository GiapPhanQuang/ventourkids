package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountRoleId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Repository for persisting role assignments made to accounts.
 */
public interface AccountRoleAssignmentRepository extends JpaRepository<AccountRoleAssignment, AccountRoleId> {
    long countByRole_Id(UUID roleId);

    @Query("SELECT DISTINCT ara.role.code FROM AccountRoleAssignment ara WHERE ara.account.id = :accountId ORDER BY ara.role.code")
    List<String> findRoleCodesByAccountId(@Param("accountId") UUID accountId);

    boolean existsByAccount_IdAndRole_Code(UUID accountId, String roleCode);

    void deleteByAccount_Id(UUID accountId);
}
