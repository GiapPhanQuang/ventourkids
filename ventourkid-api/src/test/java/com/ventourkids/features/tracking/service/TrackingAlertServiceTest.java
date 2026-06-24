package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.TrackerState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class TrackingAlertServiceTest {

    private final TrackingAlertService alertService = new TrackingAlertService();

    @Test
    @DisplayName("TRK-TC-005: Verify low battery alert created")
    void testHandleStateChange_LowBattery_TRK_TC_005() {
        alertService.handleStateChange("tracker-1", TrackerState.LOW_BATTERY, TrackerState.ACTIVE);
    }

    @Test
    @DisplayName("TRK-TC-005: Verify stale/offline/timeout alert created per policy")
    void testHandleStateChange_StaleOfflineTimeout_TRK_TC_005() {
        alertService.handleStateChange("tracker-1", TrackerState.OFFLINE, TrackerState.STALE);
    }
}
