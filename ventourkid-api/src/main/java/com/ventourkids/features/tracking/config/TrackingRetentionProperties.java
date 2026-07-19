package com.ventourkids.features.tracking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "ventourkids.tracking.retention")
public class TrackingRetentionProperties {
    private int telemetryRetentionDays = 30;
    private int ingestionLogRetentionDays = 14;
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

    public int getIngestionLogRetentionDays() {
        return ingestionLogRetentionDays;
    }

    public void setIngestionLogRetentionDays(int ingestionLogRetentionDays) {
        this.ingestionLogRetentionDays = ingestionLogRetentionDays;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }
}
