package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.LatestTrackerLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LatestTrackerLocationRepository extends JpaRepository<LatestTrackerLocation, UUID> {
    List<LatestTrackerLocation> findByOperationPlanIdOrderByRecordedAtDesc(UUID operationPlanId);
    Optional<LatestTrackerLocation> findByAssignmentId(UUID assignmentId);
}

