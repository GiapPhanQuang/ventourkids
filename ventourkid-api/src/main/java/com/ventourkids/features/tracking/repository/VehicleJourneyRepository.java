package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.VehicleJourney;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleJourneyRepository extends JpaRepository<VehicleJourney, UUID> {
    Optional<VehicleJourney> findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(
            UUID operationVehicleId, List<String> statuses);
    Optional<VehicleJourney> findByIdAndOperationPlanId(UUID id, UUID operationPlanId);
}

