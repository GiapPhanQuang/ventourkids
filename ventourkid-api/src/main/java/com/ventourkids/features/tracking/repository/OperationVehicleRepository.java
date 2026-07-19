package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationVehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OperationVehicleRepository extends JpaRepository<OperationVehicle, UUID> {
    List<OperationVehicle> findByOperationPlanIdAndStatusOrderByVehicleCode(UUID operationPlanId, String status);
    Optional<OperationVehicle> findByIdAndOperationPlanId(UUID id, UUID operationPlanId);
}

