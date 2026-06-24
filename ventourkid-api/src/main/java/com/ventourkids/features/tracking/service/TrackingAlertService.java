package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.TrackerState;
import org.springframework.stereotype.Service;

@Service
public class TrackingAlertService {
    public void handleStateChange(String trackerId, TrackerState oldState, TrackerState newState) {
        // Minimum implementation to pass tests
    }
}
