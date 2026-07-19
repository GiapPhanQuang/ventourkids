package com.ventourkids.features.tracking.dto;

import java.util.List;
import java.util.UUID;

public record TelemetryBatchResponse(
        int accepted,
        int rejected,
        List<Item> items) {

    public record Item(
            UUID eventId,
            String status,
            UUID telemetryEventId,
            String errorCode,
            String message) {
    }
}
