package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.IngestionSource;
import com.ventourkids.features.tracking.entity.TrackerState;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

@Service
public class TrackingMetricsService {
    private final MeterRegistry meterRegistry;

    public TrackingMetricsService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    // ── Ingestion ────────────────────────────────────────────────────────────────

    public void telemetryAccepted(IngestionSource source) {
        Counter.builder("tracking.telemetry.ingested")
                .tag("source", source.name())
                .tag("status", "ACCEPTED")
                .description("Accepted telemetry events")
                .register(meterRegistry)
                .increment();
    }

    public void telemetryRejected(IngestionSource source, String failureCode) {
        Counter.builder("tracking.telemetry.ingested")
                .tag("source", source.name())
                .tag("status", "REJECTED")
                .tag("failure_code", failureCode == null ? "UNKNOWN" : failureCode)
                .description("Rejected telemetry events")
                .register(meterRegistry)
                .increment();
    }

    /** Records end-to-end ingestion latency: device recordedAt → server receivedAt. */
    public void ingestionLatencyMs(long latencyMs, IngestionSource source) {
        Timer.builder("tracking.telemetry.ingestion.latency")
                .tag("source", source.name())
                .description("End-to-end telemetry ingestion latency (device time → server received)")
                .register(meterRegistry)
                .record(Duration.ofMillis(latencyMs));
    }

    public void telemetryProcessed(String qualityStatus) {
        Counter.builder("tracking.telemetry.processed")
                .tag("quality", qualityStatus)
                .description("Processed telemetry events by quality gate result")
                .register(meterRegistry)
                .increment();
    }

    // ── Device state ─────────────────────────────────────────────────────────────

    public void trackerStateTransition(TrackerState targetState, int count) {
        if (count <= 0) return;
        Counter.builder("tracking.device.state.transitions")
                .tag("target_state", targetState.name())
                .description("Device tracker state transitions")
                .register(meterRegistry)
                .increment(count);
    }

    // ── Outbox ───────────────────────────────────────────────────────────────────

    public void outboxDispatch(String status) {
        Counter.builder("tracking.outbox.dispatch")
                .tag("status", status) // SUCCESS | FAILED | SKIPPED
                .description("Outbox dispatch attempt outcomes")
                .register(meterRegistry)
                .increment();
    }

    /**
     * Register a Gauge backed by a live AtomicInteger in TrackingOutboxDispatcher
     * so Prometheus scrapes real pending count.
     */
    public void registerOutboxBacklogGauge(AtomicInteger pendingCount) {
        Gauge.builder("tracking.outbox.pending", pendingCount,
                        (AtomicInteger ai) -> (double) ai.get())
                .description("Number of unprocessed outbox records (Kafka lag indicator)")
                .register(meterRegistry);
    }

    /** Convenience – register from a supplier. */
    public void registerOutboxBacklogGauge(Supplier<Number> supplier) {
        Gauge.builder("tracking.outbox.pending", supplier,
                        (Supplier<Number> s) -> s.get().doubleValue())
                .description("Number of unprocessed outbox records (Kafka lag indicator)")
                .register(meterRegistry);
    }

    // ── SSE / Realtime ───────────────────────────────────────────────────────────

    /**
     * Register a gauge for active SSE clients backed by the live counter in
     * TrackingSseService. Call once at service startup.
     */
    public void registerSseClientGauge(AtomicInteger liveCount) {
        Gauge.builder("tracking.sse.clients.active", liveCount,
                        (AtomicInteger ai) -> (double) ai.get())
                .description("Number of active SSE streaming clients")
                .register(meterRegistry);
    }

    /** SSE stream lifecycle events: OPENED | COMPLETED | TIMEOUT | ERROR */
    public void sseLifecycle(String event) {
        Counter.builder("tracking.sse.lifecycle")
                .tag("event", event)
                .description("SSE stream lifecycle events")
                .register(meterRegistry)
                .increment();
    }

    // ── Alerts ───────────────────────────────────────────────────────────────────

    /** Called when a new alert is opened. */
    public void alertOpened(String alertType) {
        Counter.builder("tracking.alert.opened")
                .tag("alert_type", alertType == null ? "UNKNOWN" : alertType)
                .description("Alerts opened by type")
                .register(meterRegistry)
                .increment();
    }

    /** Called whenever an alert changes state (OPEN→ACK, OPEN→RESOLVED, etc.). */
    public void alertStateChange(String alertType, String fromState, String toState) {
        Counter.builder("tracking.alert.state.changes")
                .tag("alert_type", alertType == null ? "UNKNOWN" : alertType)
                .tag("from", fromState)
                .tag("to", toState)
                .description("Alert state transition counter")
                .register(meterRegistry)
                .increment();
    }

    /** Called when an alert is escalated to the next responder. */
    public void alertEscalated(String alertType, String targetRole) {
        Counter.builder("tracking.alert.escalations")
                .tag("alert_type", alertType == null ? "UNKNOWN" : alertType)
                .tag("target_role", targetRole == null ? "UNKNOWN" : targetRole)
                .description("Alert escalation counter")
                .register(meterRegistry)
                .increment();
    }

    // ── ETA / Map4D ──────────────────────────────────────────────────────────────

    /** ETA computation outcome. result: OK | CACHED | PROVIDER_ERROR | UNAVAILABLE */
    public void etaComputed(String result) {
        Counter.builder("tracking.eta.computed")
                .tag("result", result)
                .description("ETA computation outcomes")
                .register(meterRegistry)
                .increment();
    }

    /** Map4D API call. status: OK | ERROR | CACHE_HIT */
    public void map4dCall(String operation, String status) {
        Counter.builder("tracking.map4d.calls")
                .tag("operation", operation)
                .tag("status", status)
                .description("Map4D API call counter")
                .register(meterRegistry)
                .increment();
    }

    // ── Notifications ────────────────────────────────────────────────────────────

    /** channel: IN_APP | PUSH | EMAIL | SMS — status: SENT | RETRY | FAILED */
    public void notificationDelivery(String channel, String status) {
        Counter.builder("tracking.notification.deliveries")
                .tag("channel", channel)
                .tag("status", status)
                .description("Notification delivery attempts per channel")
                .register(meterRegistry)
                .increment();
    }

    // ── MQTT Broker ──────────────────────────────────────────────────────────────

    /** Broker provisioning outcome. status: SUCCESS | FAILED | SKIPPED | RETRIED */
    public void brokerProvisioning(String status) {
        Counter.builder("tracking.broker.provisioning")
                .tag("status", status)
                .description("GPS device broker provisioning outcomes")
                .register(meterRegistry)
                .increment();
    }

    // ── Retention ────────────────────────────────────────────────────────────────

    public void retentionDeleted(String tableName, int count) {
        if (count <= 0) return;
        Counter.builder("tracking.retention.deleted")
                .tag("table", tableName)
                .description("Rows deleted by retention service")
                .register(meterRegistry)
                .increment(count);
    }

    // ── Generic provider ─────────────────────────────────────────────────────────

    public void providerCall(String provider, String operation, String status) {
        Counter.builder("tracking.provider.calls")
                .tag("provider", provider)
                .tag("operation", operation)
                .tag("status", status)
                .register(meterRegistry)
                .increment();
    }
}
