package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TrackingIncident;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TrackingIncidentRepository extends JpaRepository<TrackingIncident, UUID> {
    Optional<TrackingIncident> findByIdempotencyKey(String idempotencyKey);
    Page<TrackingIncident> findByOperationPlanId(UUID operationPlanId, Pageable pageable);
    Optional<TrackingIncident> findByIdAndOperationPlanId(UUID id, UUID operationPlanId);
}
