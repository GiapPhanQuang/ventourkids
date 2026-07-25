package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationCheckpoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository("trackingOperationCheckpointRepository")
public interface OperationCheckpointRepository extends JpaRepository<OperationCheckpoint, UUID> {
    List<OperationCheckpoint> findByOperationPlanIdOrderBySortOrderAsc(UUID operationPlanId);
}
