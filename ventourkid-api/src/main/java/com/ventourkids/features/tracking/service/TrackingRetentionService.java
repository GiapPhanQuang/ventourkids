package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.config.TrackingRetentionProperties;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TelemetryIngestionLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class TrackingRetentionService {
    private static final Logger logger = LoggerFactory.getLogger(TrackingRetentionService.class);
    private final TelemetryEventRepository telemetryEventRepository;
    private final TelemetryIngestionLogRepository telemetryIngestionLogRepository;
    private final TrackingRetentionProperties properties;
    private final TrackingMetricsService trackingMetricsService;

    public TrackingRetentionService(
            TelemetryEventRepository telemetryEventRepository,
            TelemetryIngestionLogRepository telemetryIngestionLogRepository,
            TrackingRetentionProperties properties,
            TrackingMetricsService trackingMetricsService) {
        this.telemetryEventRepository = telemetryEventRepository;
        this.telemetryIngestionLogRepository = telemetryIngestionLogRepository;
        this.properties = properties;
        this.trackingMetricsService = trackingMetricsService;
    }

    @Scheduled(cron = "0 0 2 * * ?") // Run at 2 AM every day
    @Transactional
    public void cleanupOldTelemetry() {
        logger.info("Starting telemetry retention cleanup job...");
        Instant cutoff = Instant.now().minus(properties.getTelemetryRetentionDays(), ChronoUnit.DAYS);
        Instant logCutoff = Instant.now().minus(properties.getIngestionLogRetentionDays(), ChronoUnit.DAYS);
        
        int deletedEvents = 0;
        int deletedLogs = 0;
        int batchSize = properties.getBatchSize();
        
        int deletedInBatch;
        do {
            deletedInBatch = telemetryEventRepository.deleteOldEvents(cutoff, batchSize);
            deletedEvents += deletedInBatch;
        } while (deletedInBatch == batchSize);
        trackingMetricsService.retentionDeleted("telemetry_events", deletedEvents);
        
        do {
            deletedInBatch = telemetryIngestionLogRepository.deleteOldLogs(logCutoff, batchSize);
            deletedLogs += deletedInBatch;
        } while (deletedInBatch == batchSize);
        trackingMetricsService.retentionDeleted("telemetry_ingestion_logs", deletedLogs);
        
        logger.info("Telemetry retention cleanup completed. Deleted {} old events and {} old logs.", deletedEvents, deletedLogs);
    }
}
