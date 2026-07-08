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

    boolean existsByDeviceAndNonceHash(GpsDevice device, String nonceHash);

    Optional<TelemetryEvent> findFirstByDeviceOrderByRecordedAtDesc(GpsDevice device);

    Optional<TelemetryEvent> findFirstByAssignmentIdOrderByRecordedAtDesc(UUID assignmentId);

    List<TelemetryEvent> findTop50ByOrderByRecordedAtDesc();

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "DELETE FROM telemetry_events WHERE id IN (SELECT id FROM telemetry_events WHERE recorded_at < :cutoff LIMIT :batchSize)", nativeQuery = true)
    int deleteOldEvents(@org.springframework.data.repository.query.Param("cutoff") Instant cutoff, @org.springframework.data.repository.query.Param("batchSize") int batchSize);

    List<TelemetryEvent> findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(
            UUID assignmentId,
            Instant from,
            Instant to);
}
