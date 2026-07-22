package com.ventourkids.management.operationplan.repository;

import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OperationVehicleRosterRepository extends JpaRepository<OperationVehicleRoster, UUID> {
    Optional<OperationVehicleRoster> findFirstByRosterStudentIdAndActiveTrue(UUID rosterStudentId);

    List<OperationVehicleRoster> findByOperationPlanIdAndActiveTrue(UUID operationPlanId);

    long countByOperationVehicleIdAndActiveTrue(UUID operationVehicleId);
}
