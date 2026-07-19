package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TelemetryEventRepository extends JpaRepository<TelemetryEvent, UUID> {
    boolean existsByDeviceAndEventId(GpsDevice device, UUID eventId);

    boolean existsByDeviceAndRecordedAtAndSequenceNo(GpsDevice device, Instant recordedAt, Long sequenceNo);

    boolean existsByDeviceAndBootIdAndSequenceNo(GpsDevice device, UUID bootId, Long sequenceNo);

    boolean existsByDeviceAndNonceHash(GpsDevice device, String nonceHash);

    Optional<TelemetryEvent> findFirstByDeviceOrderByRecordedAtDesc(GpsDevice device);

    List<TelemetryEvent> findTop3ByDeviceAndEventTypeAndQualityStatusInOrderByRecordedAtDesc(
            GpsDevice device,
            com.ventourkids.features.tracking.entity.TelemetryEventType eventType,
            List<com.ventourkids.features.tracking.entity.TelemetryQualityStatus> qualityStatuses);

    Optional<TelemetryEvent> findFirstByAssignmentIdOrderByRecordedAtDesc(UUID assignmentId);

    List<TelemetryEvent> findTop50ByOrderByRecordedAtDesc();

    @org.springframework.data.jpa.repository.Query(value = """
            SELECT telemetry.*
            FROM telemetry_events telemetry
            JOIN tracker_assignments assignment ON assignment.id = telemetry.assignment_id
            WHERE assignment.operation_plan_id = :operationPlanId
            ORDER BY telemetry.recorded_at DESC
            LIMIT 50
            """, nativeQuery = true)
    List<TelemetryEvent> findLatestForOperationPlan(
            @org.springframework.data.repository.query.Param("operationPlanId") UUID operationPlanId);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = """
            DELETE FROM telemetry_events
             WHERE id IN (
                 SELECT telemetry.id
                   FROM telemetry_events telemetry
                  WHERE telemetry.recorded_at < :cutoff
                    AND NOT EXISTS (
                        SELECT 1 FROM latest_tracker_locations latest
                        WHERE latest.telemetry_event_id = telemetry.id
                    )
                    AND NOT EXISTS (
                        SELECT 1 FROM operation_checkpoint_events checkpoint_event
                        WHERE checkpoint_event.telemetry_event_id = telemetry.id
                    )
                    AND NOT EXISTS (
                        SELECT 1 FROM tracking_processing_outbox outbox
                        WHERE outbox.telemetry_event_id = telemetry.id
                    )
                  ORDER BY telemetry.recorded_at
                  LIMIT :batchSize
             )
            """, nativeQuery = true)
    int deleteOldEvents(@org.springframework.data.repository.query.Param("cutoff") Instant cutoff, @org.springframework.data.repository.query.Param("batchSize") int batchSize);

    List<TelemetryEvent> findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(
            UUID assignmentId,
            Instant from,
            Instant to);
}
