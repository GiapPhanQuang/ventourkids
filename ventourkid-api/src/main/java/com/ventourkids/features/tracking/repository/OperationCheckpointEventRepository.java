package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;
import java.util.Set;

public interface OperationCheckpointEventRepository extends JpaRepository<OperationCheckpointEvent, UUID> {
    Optional<OperationCheckpointEvent> findByIdempotencyKey(String idempotencyKey);

    @Query("select distinct event.checkpointId from OperationCheckpointEvent event "
            + "where event.journeyId = :journeyId and event.eventType = 'ARRIVAL'")
    Set<UUID> findConfirmedArrivalCheckpointIds(@Param("journeyId") UUID journeyId);
}
