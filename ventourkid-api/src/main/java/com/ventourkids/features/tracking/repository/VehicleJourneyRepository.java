package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.VehicleJourney;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VehicleJourneyRepository extends JpaRepository<VehicleJourney, UUID> {
    List<VehicleJourney> findByOperationPlanId(UUID operationPlanId);
    Optional<VehicleJourney> findByOperationVehicleIdAndStatusNotIn(UUID operationVehicleId, List<String> terminalStatuses);
    List<VehicleJourney> findByOperationVehicleId(UUID operationVehicleId);
}
