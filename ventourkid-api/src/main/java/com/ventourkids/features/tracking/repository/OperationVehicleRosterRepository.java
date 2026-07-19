package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationVehicleRoster;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.List;

public interface OperationVehicleRosterRepository extends JpaRepository<OperationVehicleRoster, UUID> {
    List<OperationVehicleRoster> findByOperationVehicleIdAndActiveTrue(UUID operationVehicleId);
    Optional<OperationVehicleRoster> findByRosterStudentIdAndOperationPlanIdAndActiveTrue(
            UUID rosterStudentId, UUID operationPlanId);
    List<OperationVehicleRoster> findByOperationVehicleIdAndActiveTrueOrderByAssignedAt(UUID operationVehicleId);
    long countByOperationVehicleIdAndActiveTrue(UUID operationVehicleId);
}

