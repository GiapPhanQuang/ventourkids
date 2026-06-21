package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.AccountRoleAssignment;
import com.ventourkids.features.identity.entity.AccountRoleId;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for persisting role assignments made to accounts.
 */
public interface AccountRoleAssignmentRepository extends JpaRepository<AccountRoleAssignment, AccountRoleId> {
}
