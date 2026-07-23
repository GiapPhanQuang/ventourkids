package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TrackerAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TrackerAssignmentRepository extends JpaRepository<TrackerAssignment, UUID> {
    Optional<TrackerAssignment> findByDeviceIdAndActiveTrue(UUID deviceId);
    List<TrackerAssignment> findByOperationPlanIdAndActiveTrue(UUID operationPlanId);
    List<TrackerAssignment> findByOperationVehicleIdAndActiveTrue(UUID operationVehicleId);
    Optional<TrackerAssignment> findByRosterStudentIdAndActiveTrue(UUID rosterStudentId);
    List<TrackerAssignment> findByDeviceId(UUID deviceId);
    List<TrackerAssignment> findByOperationPlanId(UUID operationPlanId);
}
