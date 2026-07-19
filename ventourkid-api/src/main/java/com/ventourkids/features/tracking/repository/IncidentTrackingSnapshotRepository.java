package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.IncidentTrackingSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface IncidentTrackingSnapshotRepository extends JpaRepository<IncidentTrackingSnapshot, UUID> {
    Optional<IncidentTrackingSnapshot> findByIncidentId(UUID incidentId);
}
