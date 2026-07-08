package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TrackerAssignmentRepository extends JpaRepository<TrackerAssignment, UUID> {
    Optional<TrackerAssignment> findByDeviceAndActiveTrue(GpsDevice device);

    Optional<TrackerAssignment> findByTargetTypeAndTargetIdAndActiveTrue(
            AssignmentTargetType targetType,
            UUID targetId);

    boolean existsByDeviceAndActiveTrue(GpsDevice device);

    List<TrackerAssignment> findByOperationPlanIdAndActiveTrue(UUID operationPlanId);

    Optional<TrackerAssignment> findByTargetTypeAndTargetIdAndOperationPlanIdAndActiveTrue(
            AssignmentTargetType targetType,
            UUID targetId,
            UUID operationPlanId);
}
