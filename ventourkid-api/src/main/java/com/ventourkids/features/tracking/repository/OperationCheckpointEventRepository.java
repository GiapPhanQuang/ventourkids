package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OperationCheckpointEventRepository extends JpaRepository<OperationCheckpointEvent, UUID> {
    List<OperationCheckpointEvent> findByJourneyId(UUID journeyId);
    Optional<OperationCheckpointEvent> findByIdempotencyKey(String idempotencyKey);
    boolean existsByIdempotencyKey(String idempotencyKey);
    Optional<OperationCheckpointEvent> findByJourneyIdAndCheckpointIdAndEventType(
            UUID journeyId, UUID checkpointId, String eventType);
}
