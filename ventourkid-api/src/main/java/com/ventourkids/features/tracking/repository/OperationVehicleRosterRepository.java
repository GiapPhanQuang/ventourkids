package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationVehicleRoster;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository("trackingOperationVehicleRosterRepository")
public interface OperationVehicleRosterRepository extends JpaRepository<OperationVehicleRoster, UUID> {
    List<OperationVehicleRoster> findByOperationVehicleId(UUID operationVehicleId);
    Optional<OperationVehicleRoster> findByOperationVehicleIdAndRosterStudentIdAndUnassignedAtIsNull(UUID operationVehicleId, UUID rosterStudentId);
    List<OperationVehicleRoster> findByRosterStudentIdAndUnassignedAtIsNull(UUID rosterStudentId);
}
