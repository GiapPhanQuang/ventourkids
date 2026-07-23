package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OperationGroupRepository extends JpaRepository<OperationGroup, UUID> {
    List<OperationGroup> findByOperationPlanIdOrderByCreatedAtAsc(UUID operationPlanId);

    boolean existsByOperationPlanIdAndOperationVehicleIdAndTourGuideProfileId(
            UUID operationPlanId, UUID operationVehicleId, UUID tourGuideProfileId);
}
