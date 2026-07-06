package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.config.TrackerStateProperties;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrackerStateRefreshServiceTest {
    @Test
    void refreshDeviceStatesMarksStaleAndOfflineDevices() {
        GpsDeviceRepository repository = mock(GpsDeviceRepository.class);
        TrackerStateProperties properties = new TrackerStateProperties();
        properties.setStaleThreshold(Duration.ofMinutes(5));
        properties.setOfflineThreshold(Duration.ofMinutes(30));
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

        GpsDevice stale = new GpsDevice();
        stale.setTrackerState(TrackerState.ACTIVE);
        stale.setLastSeenAt(Instant.now().minus(Duration.ofMinutes(10)));

        GpsDevice offline = new GpsDevice();
        offline.setTrackerState(TrackerState.STALE);
        offline.setLastSeenAt(Instant.now().minus(Duration.ofMinutes(45)));

        when(repository.findByTrackerStateInAndLastSeenAtBefore(anyCollection(), any(Instant.class)))
                .thenReturn(List.of(stale), List.of(offline));

        TrackerStateRefreshService service = new TrackerStateRefreshService(
                repository,
                properties,
                new TrackingMetricsService(meterRegistry));

        service.refreshDeviceStates();

        assertThat(stale.getTrackerState()).isEqualTo(TrackerState.STALE);
        assertThat(offline.getTrackerState()).isEqualTo(TrackerState.OFFLINE);
        verify(repository).saveAll(List.of(stale));
        verify(repository).saveAll(List.of(offline));
        assertThat(meterRegistry.counter("tracking.device.state.transitions", "target_state", "STALE").count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.counter("tracking.device.state.transitions", "target_state", "OFFLINE").count())
                .isEqualTo(1.0);
    }
}
