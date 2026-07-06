package com.ventourkids.features.tracking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@ConfigurationProperties(prefix = "ventourkids.tracking.state")
public class TrackerStateProperties {
    private Duration staleThreshold = Duration.ofMinutes(5);
    private Duration offlineThreshold = Duration.ofMinutes(30);

    public Duration getStaleThreshold() {
        return staleThreshold;
    }

    public void setStaleThreshold(Duration staleThreshold) {
        this.staleThreshold = staleThreshold;
    }

    public Duration getOfflineThreshold() {
        return offlineThreshold;
    }

    public void setOfflineThreshold(Duration offlineThreshold) {
        this.offlineThreshold = offlineThreshold;
    }
}
