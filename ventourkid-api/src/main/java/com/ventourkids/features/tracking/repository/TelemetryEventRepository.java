package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TelemetryEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TelemetryEventRepository extends JpaRepository<TelemetryEvent, UUID> {
    List<TelemetryEvent> findByOperationPlanIdOrderByRecordedAtAsc(UUID operationPlanId);
    List<TelemetryEvent> findByOperationPlanIdAndRecordedAtBetweenOrderByRecordedAtAsc(UUID operationPlanId, Instant start, Instant end);

    long deleteByOperationPlanId(UUID operationPlanId);
}
