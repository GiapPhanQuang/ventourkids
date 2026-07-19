package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TrackingEtaSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;
import java.util.Collection;
import java.util.List;

public interface TrackingEtaSnapshotRepository extends JpaRepository<TrackingEtaSnapshot, UUID> {
    List<TrackingEtaSnapshot> findByAssignmentIdIn(Collection<UUID> assignmentIds);
}
