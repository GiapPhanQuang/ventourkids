package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OperationCheckpointEventRepository extends JpaRepository<OperationCheckpointEvent, UUID> {
    List<OperationCheckpointEvent> findByJourneyId(UUID journeyId);
    Optional<OperationCheckpointEvent> findByIdempotencyKey(String idempotencyKey);
    boolean existsByIdempotencyKey(String idempotencyKey);
    @Query(value = """
            SELECT e.checkpoint_id AS checkpointId,
                   j.operation_vehicle_id AS operationVehicleId,
                   COALESCE(NULLIF(v.plate_number, ''), NULLIF(v.external_label, ''), NULLIF(v.vehicle_type, ''), 'Xe') AS vehicleLabel,
                   e.occurred_at AS arrivedAt,
                   e.source AS source
            FROM operation_checkpoint_events e
            JOIN vehicle_journeys j ON j.id = e.journey_id
            JOIN operation_vehicles v ON v.id = j.operation_vehicle_id
            WHERE j.operation_plan_id = :operationPlanId
              AND e.event_type = 'ARRIVAL'
            ORDER BY e.checkpoint_id, e.occurred_at ASC
            """, nativeQuery = true)
    List<CheckpointVehicleArrivalProjection> findVehicleArrivalsByOperationPlanId(
            @Param("operationPlanId") UUID operationPlanId);
    Optional<OperationCheckpointEvent> findByJourneyIdAndCheckpointIdAndEventType(
            UUID journeyId, UUID checkpointId, String eventType);

    /** Drop the telemetry pointer so retention can delete telemetry_events without breaking this FK. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE operation_checkpoint_events
            SET telemetry_event_id = NULL
            WHERE telemetry_event_id IN (
                SELECT id FROM telemetry_events WHERE operation_plan_id = :operationPlanId
            )
            """, nativeQuery = true)
    int detachTelemetryByOperationPlanId(@Param("operationPlanId") UUID operationPlanId);
}
