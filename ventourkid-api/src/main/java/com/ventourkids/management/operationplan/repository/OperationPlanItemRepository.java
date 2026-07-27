package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationPlanItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OperationPlanItemRepository extends JpaRepository<OperationPlanItem, UUID> {
    boolean existsByOperationPlanId(UUID operationPlanId);

    boolean existsByOperationPlanIdAndItemKind(UUID operationPlanId, String itemKind);

    List<OperationPlanItem> findByOperationPlanIdOrderBySortOrderAsc(UUID operationPlanId);
}
