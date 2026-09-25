package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OperationCheckpointRepository extends JpaRepository<OperationCheckpoint, UUID> {

    List<OperationCheckpoint> findByOperationPlanIdOrderBySortOrderAsc(UUID operationPlanId);

    /**
     * READY plans whose earliest PICKUP checkpoint (đón học sinh tại trường) has reached
     * {@code planned_start}.
     */
    @Query("""
            select cp.operationPlanId
              from OperationCheckpoint cp
             where upper(cp.kind) = 'PICKUP'
               and cp.plannedStart is not null
               and cp.plannedStart <= :now
               and cp.sortOrder = (
                    select min(firstPickup.sortOrder)
                      from OperationCheckpoint firstPickup
                     where firstPickup.operationPlanId = cp.operationPlanId
                       and upper(firstPickup.kind) = 'PICKUP'
               )
               and exists (
                    select 1
                      from OperationPlan plan
                     where plan.id = cp.operationPlanId
                       and plan.status = com.ventourkids.management.operationplan.entity.OperationPlanStatus.READY
               )
            """)
    List<UUID> findReadyPlanIdsAtPickupTime(@Param("now") Instant now);

    boolean existsByOperationPlanId(UUID operationPlanId);

    /** Keep earliest checkpoint per sort_order; delete newer race duplicates. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            DELETE FROM operation_checkpoints dup
            USING operation_checkpoints keep
            WHERE dup.operation_plan_id = :planId
              AND keep.operation_plan_id = :planId
              AND dup.sort_order = keep.sort_order
              AND (dup.created_at > keep.created_at
                   OR (dup.created_at = keep.created_at AND dup.id > keep.id))
            """, nativeQuery = true)
    int deleteDuplicateCheckpointsBySortOrder(@Param("planId") UUID planId);
}
