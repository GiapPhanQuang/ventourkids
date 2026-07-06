package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.config.TrackingRetentionProperties;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TelemetryIngestionLogRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrackingRetentionServiceTest {
    @Test
    void cleanupOldTelemetryDeletesInBatchesAndRecordsMetrics() {
        TelemetryEventRepository eventRepository = mock(TelemetryEventRepository.class);
        TelemetryIngestionLogRepository logRepository = mock(TelemetryIngestionLogRepository.class);
        TrackingRetentionProperties properties = new TrackingRetentionProperties();
        properties.setTelemetryRetentionDays(30);
        properties.setBatchSize(2);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

        when(eventRepository.deleteOldEvents(any(Instant.class), eq(2))).thenReturn(2, 1);
        when(logRepository.deleteOldLogs(any(Instant.class), eq(2))).thenReturn(2, 0);

        TrackingRetentionService service = new TrackingRetentionService(
                eventRepository,
                logRepository,
                properties,
                new TrackingMetricsService(meterRegistry));

        service.cleanupOldTelemetry();

        verify(eventRepository, times(2)).deleteOldEvents(any(Instant.class), eq(2));
        verify(logRepository, times(2)).deleteOldLogs(any(Instant.class), eq(2));
        assertThat(meterRegistry.counter("tracking.retention.deleted", "table", "telemetry_events").count())
                .isEqualTo(3.0);
        assertThat(meterRegistry.counter("tracking.retention.deleted", "table", "telemetry_ingestion_logs").count())
                .isEqualTo(2.0);
    }
}
