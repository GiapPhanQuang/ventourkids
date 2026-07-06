package com.ventourkids.features.tracking.repository;

import com.ventourkids.features.tracking.entity.TelemetryIngestionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TelemetryIngestionLogRepository extends JpaRepository<TelemetryIngestionLog, UUID> {
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "DELETE FROM telemetry_ingestion_logs WHERE id IN (SELECT id FROM telemetry_ingestion_logs WHERE received_at < :cutoff LIMIT :batchSize)", nativeQuery = true)
    int deleteOldLogs(@org.springframework.data.repository.query.Param("cutoff") java.time.Instant cutoff, @org.springframework.data.repository.query.Param("batchSize") int batchSize);
}
