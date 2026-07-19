package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationStaffAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OperationStaffAssignmentRepository extends JpaRepository<OperationStaffAssignment, UUID> {
    boolean existsByOperationPlanIdAndAccountIdAndStatus(UUID operationPlanId, UUID accountId, String status);
    Optional<OperationStaffAssignment> findByOperationPlanIdAndAccountIdAndDutyRoleAndStatus(
            UUID operationPlanId, UUID accountId, String dutyRole, String status);
    List<OperationStaffAssignment> findByOperationPlanIdAndStatusOrderByDutyRole(UUID operationPlanId, String status);
    Optional<OperationStaffAssignment> findFirstByOperationPlanIdAndDutyRoleAndStatus(
            UUID operationPlanId, String dutyRole, String status);

    @Query("""
            select assignment from OperationStaffAssignment assignment
            where assignment.accountId = :accountId
              and assignment.status = 'ACTIVE'
              and assignment.validFrom <= :now
              and (assignment.validUntil is null or assignment.validUntil > :now)
            order by assignment.assignedAt desc
            """)
    List<OperationStaffAssignment> findActiveForAccount(UUID accountId, Instant now);
}

