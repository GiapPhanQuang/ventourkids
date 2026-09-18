package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TelemetrySyncProcessorTest {

    @Mock
    private TrackingAlertService trackingAlertService;
    @Mock
    private TrackingSseService trackingSseService;
    @Mock
    private GeofenceCheckpointService geofenceCheckpointService;
    @Mock
    private TrackingQueryJdbcRepository trackingQueryJdbcRepository;
    @Mock
    private OperationVehicleRepository operationVehicleRepository;

    private TelemetrySyncProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new TelemetrySyncProcessor(
                trackingAlertService,
                trackingSseService,
                geofenceCheckpointService,
                trackingQueryJdbcRepository,
                operationVehicleRepository,
                new ObjectMapper());
    }

    @Test
    void freshPositionResolvesLostSignalWithGuideAndVehicle() {
        TelemetryEvent event = position("POSITION", Instant.now());
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setPlateNumber("51B-123.45");
        when(trackingQueryJdbcRepository.findGuideFullName(event.getTourGuideId()))
                .thenReturn(Optional.of("Nguyễn Văn A"));
        when(operationVehicleRepository.findByOperationPlanIdAndTourGuideProfileId(
                        event.getOperationPlanId(), event.getTourGuideId()))
                .thenReturn(Optional.of(vehicle));

        processor.processTelemetry(event);

        verify(trackingAlertService).resolveOpen(
                event.getOperationPlanId(),
                event.getTourGuideId(),
                TrackingAlertService.TYPE_GPS_SIGNAL_LOST,
                "Tín hiệu GPS điện thoại HDV Nguyễn Văn A (51B-123.45) đã trở lại");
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
