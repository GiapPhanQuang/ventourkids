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
    Optional<TelemetryEvent> findByNonceHash(String nonceHash);
    List<TelemetryEvent> findByAssignmentIdOrderByRecordedAtAsc(UUID assignmentId);
    List<TelemetryEvent> findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(UUID assignmentId, Instant start, Instant end);
    List<TelemetryEvent> findByDeviceIdOrderByRecordedAtDesc(UUID deviceId, Pageable pageable);

    long deleteByAssignmentId(UUID assignmentId);
}
