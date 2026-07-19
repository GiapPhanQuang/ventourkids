package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.TrackingProcessingOutbox;
import com.ventourkids.features.tracking.repository.TrackingProcessingOutboxRepository;
import com.ventourkids.integration.kafka.KafkaEventPublisher;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class TrackingOutboxDispatcher {
    private final TrackingProcessingOutboxRepository repository;
    private final TelemetryLocationProcessor processor;
    private final KafkaEventPublisher kafkaPublisher;
    private final TrackingMetricsService metrics;

    public TrackingOutboxDispatcher(
            TrackingProcessingOutboxRepository repository,
            TelemetryLocationProcessor processor,
            KafkaEventPublisher kafkaPublisher,
            TrackingMetricsService metrics) {
        this.repository = repository;
        this.processor = processor;
        this.kafkaPublisher = kafkaPublisher;
        this.metrics = metrics;
    }

    @Scheduled(fixedDelayString = "${ventourkids.tracking.outbox.fixed-delay-ms:2000}")
    @Transactional
    public void dispatch() {
        List<TrackingProcessingOutbox> pending = repository
                .findPendingForUpdate(Instant.now());
        for (TrackingProcessingOutbox item : pending) {
            try {
                processor.processById(item.getTelemetryEventId());
                kafkaPublisher.publishTrackingEventAndWait(item.getEventType(), item.getPayload());
                item.setStatus("PROCESSED");
                item.setProcessedAt(Instant.now());
                item.setLastError(null);
                metrics.outboxDispatch("PROCESSED");
            } catch (RuntimeException exception) {
                item.setAttempts(item.getAttempts() + 1);
                item.setLastError(trim(exception.getMessage()));
                if (item.getAttempts() >= 10) {
                    item.setStatus("FAILED");
                    metrics.outboxDispatch("FAILED");
                } else {
                    long delaySeconds = Math.min(300, 1L << Math.min(item.getAttempts(), 8));
                    item.setAvailableAt(Instant.now().plus(Duration.ofSeconds(delaySeconds)));
                    metrics.outboxDispatch("RETRY");
                }
            }
            repository.save(item);
        }
    }

    private String trim(String value) {
        if (value == null || value.length() <= 1000) return value;
        return value.substring(0, 1000);
    }

    @Scheduled(cron = "0 45 1 * * ?")
    @Transactional
    public void cleanupTerminalRows() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(7));
        int deleted;
        do {
            deleted = repository.deleteOldTerminalRows(cutoff, 1000);
        } while (deleted == 1000);
    }
}
