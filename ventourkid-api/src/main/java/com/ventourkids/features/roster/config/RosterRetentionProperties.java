package com.ventourkids.features.roster.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Retention defaults for booking-scoped roster PII.
 */
@ConfigurationProperties(prefix = "roster.retention")
@Component
public class RosterRetentionProperties {
    private int days = 30;
    private CleanupMode cleanupMode = CleanupMode.ANONYMIZE;

    public int getDays() {
        return days;
    }

    public void setDays(int days) {
        this.days = days;
    }

    public CleanupMode getCleanupMode() {
        return cleanupMode;
    }

    public void setCleanupMode(CleanupMode cleanupMode) {
        this.cleanupMode = cleanupMode;
    }

    public enum CleanupMode {
        ANONYMIZE
    }
}
