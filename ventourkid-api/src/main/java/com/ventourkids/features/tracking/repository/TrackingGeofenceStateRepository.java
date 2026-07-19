package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TrackingGeofenceState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TrackingGeofenceStateRepository extends JpaRepository<TrackingGeofenceState, UUID> {
    Optional<TrackingGeofenceState> findByAssignmentIdAndFenceTypeAndFenceReferenceId(
            UUID assignmentId, String fenceType, UUID fenceReferenceId);
}

