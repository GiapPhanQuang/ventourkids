package com.ventourkids.features.tracking.event;

import java.time.Instant;
import java.util.UUID;

public record TrackingAlertRaisedEvent(
        UUID alertId,
        UUID operationPlanId,
        String alertType,
        String severity,
        String title,
        String message,
        Instant occurredAt) {
}
