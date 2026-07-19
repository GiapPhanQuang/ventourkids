package com.ventourkids.features.tracking.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
public class TrackingRealtimeEventPublisher {
    private final ApplicationEventPublisher publisher;

    public TrackingRealtimeEventPublisher(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    public void publish(UUID operationPlanId, String eventType, Object data) {
        if (operationPlanId == null) {
            return;
        }
        publisher.publishEvent(new TrackingRealtimeEvent(
                UUID.randomUUID().toString(), operationPlanId, eventType, data, Instant.now()));
    }
}

