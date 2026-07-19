package com.ventourkids.features.tracking.service;

import java.time.Instant;
import java.util.UUID;

public record TrackingRealtimeEvent(
        String id,
        UUID operationPlanId,
        String eventType,
        Object data,
        Instant occurredAt) {
}

