package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.TrackerState;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TrackerStateServiceTest {
    private final TrackerStateService service = new TrackerStateService();
    private final Instant now = Instant.parse("2026-06-25T10:30:00Z");

    @Test
    void classifiesActiveStaleOfflineAndLowBattery() {
        assertThat(service.calculate(now.minusSeconds(120), 80, false, now)).isEqualTo(TrackerState.ACTIVE);
        assertThat(service.calculate(now.minusSeconds(360), 80, false, now)).isEqualTo(TrackerState.STALE);
        assertThat(service.calculate(now.minusSeconds(960), 80, false, now)).isEqualTo(TrackerState.OFFLINE);
        assertThat(service.calculate(now.minusSeconds(120), 10, false, now)).isEqualTo(TrackerState.LOW_BATTERY);
    }
}
