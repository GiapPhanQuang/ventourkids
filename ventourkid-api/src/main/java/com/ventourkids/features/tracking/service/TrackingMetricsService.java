package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.IngestionSource;
import com.ventourkids.features.tracking.entity.TrackerState;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;

@Service
public class TrackingMetricsService {
    private final MeterRegistry meterRegistry;

    public TrackingMetricsService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void telemetryAccepted(IngestionSource source) {
        Counter.builder("tracking.telemetry.ingested")
                .tag("source", source.name())
                .tag("status", "ACCEPTED")
                .register(meterRegistry)
                .increment();
    }

    public void telemetryRejected(IngestionSource source, String failureCode) {
        Counter.builder("tracking.telemetry.ingested")
                .tag("source", source.name())
                .tag("status", "REJECTED")
                .tag("failure_code", failureCode == null ? "UNKNOWN" : failureCode)
                .register(meterRegistry)
                .increment();
    }

    public void trackerStateTransition(TrackerState targetState, int count) {
        if (count <= 0) {
            return;
        }
        Counter.builder("tracking.device.state.transitions")
                .tag("target_state", targetState.name())
                .register(meterRegistry)
                .increment(count);
    }

    public void retentionDeleted(String tableName, int count) {
        if (count <= 0) {
            return;
        }
        Counter.builder("tracking.retention.deleted")
                .tag("table", tableName)
                .register(meterRegistry)
                .increment(count);
    }

    public void telemetryProcessed(String qualityStatus) {
        Counter.builder("tracking.telemetry.processed")
                .tag("quality", qualityStatus)
                .register(meterRegistry)
                .increment();
    }

    public void outboxDispatch(String status) {
        Counter.builder("tracking.outbox.dispatch")
                .tag("status", status)
                .register(meterRegistry)
                .increment();
    }

    public void providerCall(String provider, String operation, String status) {
        Counter.builder("tracking.provider.calls")
                .tag("provider", provider)
                .tag("operation", operation)
                .tag("status", status)
                .register(meterRegistry)
                .increment();
    }
}
