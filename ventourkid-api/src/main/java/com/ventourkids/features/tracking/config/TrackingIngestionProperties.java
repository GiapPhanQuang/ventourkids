package com.ventourkids.features.tracking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@ConfigurationProperties(prefix = "ventourkids.tracking.ingestion")
public class TrackingIngestionProperties {
    private Duration maxTimestampDrift = Duration.ofMinutes(15);
    private Duration maxOfflineAge = Duration.ofHours(24);
    private int maxPayloadSizeBytes = 16384;
    private int maxBatchPayloadSizeBytes = 1048576;
    private int maxBatchEvents = 200;
    private int liveRequestsPerMinute = 30;
    private int liveBurst = 60;
    private int batchRequestsPerMinute = 6;
    private int ipRequestsPerMinute = 600;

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

    public Duration getMaxOfflineAge() {
        return maxOfflineAge;
    }

    public void setMaxOfflineAge(Duration maxOfflineAge) {
        this.maxOfflineAge = maxOfflineAge;
    }

    public int getMaxBatchPayloadSizeBytes() {
        return maxBatchPayloadSizeBytes;
    }

    public void setMaxBatchPayloadSizeBytes(int maxBatchPayloadSizeBytes) {
        this.maxBatchPayloadSizeBytes = maxBatchPayloadSizeBytes;
    }

    public int getMaxBatchEvents() {
        return maxBatchEvents;
    }

    public void setMaxBatchEvents(int maxBatchEvents) {
        this.maxBatchEvents = maxBatchEvents;
    }

    public int getLiveRequestsPerMinute() {
        return liveRequestsPerMinute;
    }

    public void setLiveRequestsPerMinute(int liveRequestsPerMinute) {
        this.liveRequestsPerMinute = liveRequestsPerMinute;
    }

    public int getLiveBurst() {
        return liveBurst;
    }

    public void setLiveBurst(int liveBurst) {
        this.liveBurst = liveBurst;
    }

    public int getBatchRequestsPerMinute() {
        return batchRequestsPerMinute;
    }

    public void setBatchRequestsPerMinute(int batchRequestsPerMinute) {
        this.batchRequestsPerMinute = batchRequestsPerMinute;
    }

    public int getIpRequestsPerMinute() {
        return ipRequestsPerMinute;
    }

    public void setIpRequestsPerMinute(int ipRequestsPerMinute) {
        this.ipRequestsPerMinute = ipRequestsPerMinute;
    }
}
