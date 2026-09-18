package com.ventourkids.features.tracking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ventourkids.tracking.geofence-checkpoint-events")
public class GeofenceCheckpointProperties {

    private boolean enabled = true;
    private boolean requireCurrentCheckpoint = true;
    private boolean autoStartJourney = true;
    private boolean requireArrivalBeforeComplete;
    /** Enter the current checkpoint when GPS is within this radius. */
    private double radiusMeters = 150;
    /** Leave hysteresis — must be >= radiusMeters to avoid GPS flicker. */
    private double exitRadiusMeters = 200;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isRequireCurrentCheckpoint() {
        return requireCurrentCheckpoint;
    }

    public void setRequireCurrentCheckpoint(boolean requireCurrentCheckpoint) {
        this.requireCurrentCheckpoint = requireCurrentCheckpoint;
    }

    public boolean isAutoStartJourney() {
        return autoStartJourney;
    }

    public void setAutoStartJourney(boolean autoStartJourney) {
        this.autoStartJourney = autoStartJourney;
    }

    public boolean isRequireArrivalBeforeComplete() {
        return requireArrivalBeforeComplete;
    }

    public void setRequireArrivalBeforeComplete(boolean requireArrivalBeforeComplete) {
        this.requireArrivalBeforeComplete = requireArrivalBeforeComplete;
    }

    public double getRadiusMeters() {
        return radiusMeters;
    }

    public void setRadiusMeters(double radiusMeters) {
        this.radiusMeters = radiusMeters;
    }

    public double getExitRadiusMeters() {
        return exitRadiusMeters;
    }

    public void setExitRadiusMeters(double exitRadiusMeters) {
        this.exitRadiusMeters = exitRadiusMeters;
    }
}
