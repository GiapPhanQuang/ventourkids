package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OperationCheckpointRepository extends JpaRepository<OperationCheckpoint, UUID> {

    List<OperationCheckpoint> findByOperationPlanIdOrderBySortOrderAsc(UUID operationPlanId);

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
