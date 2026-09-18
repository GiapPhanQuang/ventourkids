package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TrackingAlert;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TrackingAlertRepository extends JpaRepository<TrackingAlert, UUID> {
    Optional<TrackingAlert> findByOperationPlanIdAndDedupeKeyAndStatus(UUID operationPlanId, String dedupeKey, String status);

    Optional<TrackingAlert> findFirstByOperationPlanIdAndDedupeKeyAndStatusIn(
            UUID operationPlanId, String dedupeKey, Collection<String> statuses);

    Optional<TrackingAlert> findFirstByDedupeKeyAndStatusIn(String dedupeKey, Collection<String> statuses);

    Optional<TrackingAlert> findFirstByOperationPlanIdAndDedupeKeyOrderByLastOccurredAtDesc(
            UUID operationPlanId, String dedupeKey);

    List<TrackingAlert> findByOperationPlanId(UUID operationPlanId);
    List<TrackingAlert> findByOperationPlanIdAndStatus(UUID operationPlanId, String status);
}
