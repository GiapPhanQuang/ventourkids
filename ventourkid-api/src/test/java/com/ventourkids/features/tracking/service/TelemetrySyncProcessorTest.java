package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TelemetrySyncProcessorTest {

    @Mock
    private TrackingAlertService trackingAlertService;
    @Mock
    private TrackingSseService trackingSseService;
    @Mock
    private GeofenceCheckpointService geofenceCheckpointService;

    private TelemetrySyncProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new TelemetrySyncProcessor(
                trackingAlertService, trackingSseService, geofenceCheckpointService, new ObjectMapper());
    }

    @Test
    void freshPositionResolvesLostSignal() {
        TelemetryEvent event = position("POSITION", Instant.now());

        processor.processTelemetry(event);

        verify(trackingAlertService).resolveOpen(
                event.getOperationPlanId(),
                event.getTourGuideId(),
                TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                "Tín hiệu GPS điện thoại HDV đã trở lại");
        verify(geofenceCheckpointService).process(event);
    }

    @Test
    void heartbeatWithCoordsDoesNotResolveLostSignal() {
        TelemetryEvent event = position("HEARTBEAT", Instant.now());

        processor.processTelemetry(event);

        verify(trackingAlertService, never()).resolveOpen(any(), any(), any(), any());
        verify(geofenceCheckpointService, never()).process(any());
    }

    @Test
    void stalePositionDoesNotResolveLostSignal() {
        TelemetryEvent event = position("POSITION", Instant.now().minusSeconds(91));

        processor.processTelemetry(event);

        verify(trackingAlertService, never()).resolveOpen(any(), any(), any(), any());
        verify(geofenceCheckpointService, never()).process(any());
    }

    private static TelemetryEvent position(String eventType, Instant recordedAt) {
        return TelemetryEvent.builder()
                .operationPlanId(UUID.randomUUID())
                .tourGuideId(UUID.randomUUID())
                .eventType(eventType)
                .latitude(BigDecimal.ONE)
                .longitude(BigDecimal.ONE)
                .recordedAt(recordedAt)
                .batteryLevel(80)
                .qualityStatus("ACCEPTED")
                .build();
    }
}
