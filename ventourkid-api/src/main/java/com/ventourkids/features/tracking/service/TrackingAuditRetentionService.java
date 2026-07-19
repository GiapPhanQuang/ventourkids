package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.repository.TrackingAuditEventRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
public class TrackingAuditRetentionService {
    private final TrackingAuditEventRepository repository;
    private final TrackingMetricsService metrics;

    public TrackingAuditRetentionService(
            TrackingAuditEventRepository repository,
            TrackingMetricsService metrics) {
        this.repository = repository;
        this.metrics = metrics;
    }

    @Scheduled(cron = "0 30 2 * * ?")
    @Transactional
    public void cleanup() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(365));
        int total = 0;
        int deleted;
        do {
            deleted = repository.deleteOldEvents(cutoff, 1000);
            total += deleted;
        } while (deleted == 1000);
        metrics.retentionDeleted("tracking_audit_events", total);
    }
}
