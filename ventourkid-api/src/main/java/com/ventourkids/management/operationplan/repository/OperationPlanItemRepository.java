package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OperationPlanItemRepository extends JpaRepository<OperationPlanItem, UUID> {
    boolean existsByOperationPlanId(UUID operationPlanId);

    boolean existsByOperationPlanIdAndItemKind(UUID operationPlanId, String itemKind);

    boolean existsByOperationPlanIdAndItemKindAndAnchorCheckpointId(
            UUID operationPlanId, String itemKind, UUID anchorCheckpointId);

    List<OperationPlanItem> findByOperationPlanIdOrderBySortOrderAsc(UUID operationPlanId);

    List<OperationPlanItem> findByOperationPlanIdAndItemKindOrderBySortOrderAsc(
            UUID operationPlanId, String itemKind);

    /** Keep earliest ATTENDANCE per anchor and leg; BOARDING and ALIGHTING must coexist. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            DELETE FROM operation_plan_items a
            USING operation_plan_items b
            WHERE a.operation_plan_id = :planId
              AND b.operation_plan_id = :planId
              AND a.item_kind = 'ATTENDANCE'
              AND b.item_kind = 'ATTENDANCE'
              AND a.anchor_checkpoint_id IS NOT NULL
              AND a.anchor_checkpoint_id = b.anchor_checkpoint_id
              AND COALESCE(a.attendance_config ->> 'legType', 'BOARDING')
                    = COALESCE(b.attendance_config ->> 'legType', 'BOARDING')
              AND (a.created_at > b.created_at
                   OR (a.created_at = b.created_at AND a.id > b.id))
            """, nativeQuery = true)
    int deleteDuplicateBoardingAttendance(@Param("planId") UUID planId);

    /** Before deleting dup checkpoints, repoint items to the earliest checkpoint of that sort_order. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE operation_plan_items i
            SET anchor_checkpoint_id = keep.id
            FROM operation_checkpoints dup
            JOIN operation_checkpoints keep
              ON keep.operation_plan_id = dup.operation_plan_id
             AND keep.sort_order = dup.sort_order
             AND (keep.created_at < dup.created_at
                  OR (keep.created_at = dup.created_at AND keep.id < dup.id))
            WHERE i.operation_plan_id = :planId
              AND dup.operation_plan_id = :planId
              AND i.anchor_checkpoint_id = dup.id
            """, nativeQuery = true)
    int repointItemsFromDuplicateCheckpoints(@Param("planId") UUID planId);
}
