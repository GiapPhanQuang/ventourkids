package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.IngestionSource;

public record TelemetryRequestContext(
        IngestionSource source,
        String topic,
        String ipAddress,
        String userAgent) {

    public static TelemetryRequestContext rest(String ipAddress, String userAgent) {
        return new TelemetryRequestContext(IngestionSource.REST, null, ipAddress, userAgent);
    }

    public static TelemetryRequestContext mqtt(String topic) {
        return new TelemetryRequestContext(IngestionSource.MQTT, topic, null, null);
    }
}

