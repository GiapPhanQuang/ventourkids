package com.ventourkids.features.tracking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@ConfigurationProperties(prefix = "ventourkids.tracking.ingestion")
public class TrackingIngestionProperties {
    private Duration maxTimestampDrift = Duration.ofMinutes(15);
    private int maxPayloadSizeBytes = 16384;

    public Duration getMaxTimestampDrift() {
        return maxTimestampDrift;
    }

    public void setMaxTimestampDrift(Duration maxTimestampDrift) {
        this.maxTimestampDrift = maxTimestampDrift;
    }

    public int getMaxPayloadSizeBytes() {
        return maxPayloadSizeBytes;
    }

    public void setMaxPayloadSizeBytes(int maxPayloadSizeBytes) {
        this.maxPayloadSizeBytes = maxPayloadSizeBytes;
    }
}
