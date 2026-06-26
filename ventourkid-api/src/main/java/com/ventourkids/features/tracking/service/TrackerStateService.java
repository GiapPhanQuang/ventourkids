package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.TrackerState;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class TrackerStateService {
    public TrackerState calculate(Instant lastHeartbeatAt, Integer batteryLevel, boolean replaced, Instant now) {
        if (replaced) {
            return TrackerState.REPLACED;
        }
        if (lastHeartbeatAt == null) {
            return TrackerState.UNASSIGNED;
        }
        if (batteryLevel != null && batteryLevel < 20) {
            return TrackerState.LOW_BATTERY;
        }
        Duration age = Duration.between(lastHeartbeatAt, now);
        if (age.compareTo(Duration.ofMinutes(15)) > 0) {
            return TrackerState.OFFLINE;
        }
        if (age.compareTo(Duration.ofMinutes(5)) > 0) {
            return TrackerState.STALE;
        }
        return TrackerState.ACTIVE;
    }
}
