package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TrackerAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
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

    /**
     * Releases the partial unique index {@code uq_tracker_assignments_active_device}
     * before a new active row is inserted in the same transaction.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update TrackerAssignment ta
               set ta.active = false,
                   ta.updatedAt = :now
             where ta.deviceId = :deviceId
               and ta.active = true
            """)
    int deactivateActiveByDeviceId(@Param("deviceId") UUID deviceId, @Param("now") Instant now);
}
