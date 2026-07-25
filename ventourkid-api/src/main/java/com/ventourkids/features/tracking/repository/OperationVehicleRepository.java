package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationVehicle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository("trackingOperationVehicleRepository")
public interface OperationVehicleRepository extends JpaRepository<OperationVehicle, UUID> {
    List<OperationVehicle> findByOperationPlanId(UUID operationPlanId);
}
