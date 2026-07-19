package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.entity.TrackingAlertStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TrackingAlertRepository extends JpaRepository<TrackingAlert, UUID> {
    Optional<TrackingAlert> findByDedupeKeyAndStatusIn(String dedupeKey, Collection<TrackingAlertStatus> statuses);
    Page<TrackingAlert> findByOperationPlanId(UUID operationPlanId, Pageable pageable);
    Page<TrackingAlert> findByOperationPlanIdAndStatus(UUID operationPlanId, TrackingAlertStatus status, Pageable pageable);
    Page<TrackingAlert> findByOperationPlanIdAndAssignmentIdIn(
            UUID operationPlanId, Collection<UUID> assignmentIds, Pageable pageable);
    Page<TrackingAlert> findByOperationPlanIdAndAssignmentIdInAndStatus(
            UUID operationPlanId, Collection<UUID> assignmentIds, TrackingAlertStatus status, Pageable pageable);
    List<TrackingAlert> findByStatusInAndNextEscalationAtLessThanEqual(
            Collection<TrackingAlertStatus> statuses, Instant cutoff);
}

