package com.ventourkids.features.tracking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "ventourkids.tracking.retention")
public class TrackingRetentionProperties {
    private int telemetryRetentionDays = 90;
    private int batchSize = 1000;

    public int getTelemetryRetentionDays() {
        return telemetryRetentionDays;
    }

    public void setTelemetryRetentionDays(int telemetryRetentionDays) {
        this.telemetryRetentionDays = telemetryRetentionDays;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }
}
