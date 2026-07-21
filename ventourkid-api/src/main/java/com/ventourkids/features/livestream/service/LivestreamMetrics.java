package com.ventourkids.features.livestream.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class LivestreamMetrics {
    private final MeterRegistry registry;

    public LivestreamMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void incrementRoomJoin(String outcome) {
        Counter.builder("ventourkids.livestream.room.join")
                .description("LiveKit room join token generation attempts")
                .tag("outcome", outcome)
                .register(registry)
                .increment();
    }

    public void incrementPublish(String operation, String outcome) {
        Counter.builder("ventourkids.livestream.publish")
                .description("LiveKit room publish/control operations")
                .tag("operation", operation)
                .tag("outcome", outcome)
                .register(registry)
                .increment();
    }

    public void incrementWebhook(String event, String outcome) {
        Counter.builder("ventourkids.livestream.webhook")
                .description("LiveKit webhook handling attempts")
                .tag("event", sanitize(event))
                .tag("outcome", outcome)
                .register(registry)
                .increment();
    }

    private String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "_");
    }
}
