package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationVehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OperationVehicleRepository extends JpaRepository<OperationVehicle, UUID> {
    boolean existsByOperationPlanId(UUID operationPlanId);

    List<OperationVehicle> findByOperationPlanIdOrderByCreatedAtAsc(UUID operationPlanId);

    List<OperationVehicle> findByVehicleId(UUID vehicleId);

    List<OperationVehicle> findByTourGuideProfileId(UUID tourGuideProfileId);

    Optional<OperationVehicle> findByOperationPlanIdAndTourGuideProfileId(
            UUID operationPlanId, UUID tourGuideProfileId);

    boolean existsByOperationPlanIdAndVehicleIdAndIdNot(UUID operationPlanId, UUID vehicleId, UUID id);

    boolean existsByOperationPlanIdAndTourGuideProfileIdAndIdNot(
            UUID operationPlanId, UUID tourGuideProfileId, UUID id);

    boolean existsByOperationPlanIdAndTourGuideProfileId(UUID operationPlanId, UUID tourGuideProfileId);
}
