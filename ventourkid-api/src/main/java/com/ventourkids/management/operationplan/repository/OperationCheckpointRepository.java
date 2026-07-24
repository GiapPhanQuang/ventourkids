package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OperationCheckpointRepository extends JpaRepository<OperationCheckpoint, UUID> {

    List<OperationCheckpoint> findByOperationPlanIdOrderBySortOrderAsc(UUID operationPlanId);

    boolean existsByOperationPlanId(UUID operationPlanId);
}
