package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.config.GeofenceCheckpointProperties;
import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.CheckpointGeoRow;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.CheckpointProgressRow;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GeofenceCheckpointServiceTest {

    private static final double CP_LAT = 21.028;
    private static final double CP_LNG = 105.804;

    @Mock private GeofenceCheckpointProperties properties;
    @Mock private TrackingQueryJdbcRepository trackingQueryJdbcRepository;
    @Mock private VehicleJourneyRepository vehicleJourneyRepository;
    @Mock private VehicleJourneyService vehicleJourneyService;
    @Mock private OperationCheckpointEventRepository checkpointEventRepository;
    @Mock private TrackingAlertService trackingAlertService;
    @Mock private TrackingSseService trackingSseService;
    @Mock private SameDestinationArrivalInheritance sameDestinationArrivalInheritance;

    private GeofenceCheckpointService service;

    private final UUID planId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID guideId = UUID.randomUUID();
    private final UUID journeyId = UUID.randomUUID();
    private final UUID checkpointId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        lenient().when(properties.isEnabled()).thenReturn(true);
        lenient().when(properties.isRequireCurrentCheckpoint()).thenReturn(true);
        lenient().when(properties.isAutoStartJourney()).thenReturn(true);
        lenient().when(properties.getRadiusMeters()).thenReturn(150.0);
        lenient().when(properties.getExitRadiusMeters()).thenReturn(200.0);
        service = new GeofenceCheckpointService(
                properties,
                trackingQueryJdbcRepository,
                vehicleJourneyRepository,
                vehicleJourneyService,
                checkpointEventRepository,
                trackingAlertService,
                trackingSseService,
                sameDestinationArrivalInheritance,
                new GeoMath(),
                new ObjectMapper());
    }

    @Test
    void disabledSkipsProcessing() {
        when(properties.isEnabled()).thenReturn(false);

        service.process(insideEvent());

        verify(trackingAlertService, never()).raiseOrRefresh(any(), any(), any(), any(), any(), any());
        verify(checkpointEventRepository, never()).save(any());
    }

    @Test
    void enterWritesArrivalAndGeofenceEnter() {
        stubCurrentCheckpoint();
        stubActiveJourney();
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of());
        when(checkpointEventRepository.findByJourneyIdAndCheckpointIdAndEventType(
                journeyId, checkpointId, "ARRIVAL")).thenReturn(Optional.empty());
        when(trackingAlertService.hasActive(planId, guideId, TrackingAlertService.TYPE_GEOFENCE_ENTER))
                .thenReturn(false);
        when(trackingAlertService.hasActive(planId, guideId, TrackingAlertService.TYPE_GEOFENCE_EXIT))
                .thenReturn(false);

        service.process(insideEvent());

        ArgumentCaptor<OperationCheckpointEvent> eventCaptor =
                ArgumentCaptor.forClass(OperationCheckpointEvent.class);
        verify(checkpointEventRepository).save(eventCaptor.capture());
        assertEquals("ARRIVAL", eventCaptor.getValue().getEventType());
        assertEquals("GEOFENCE", eventCaptor.getValue().getSource());
        assertNull(eventCaptor.getValue().getManualReason());
        verify(trackingAlertService).raiseOrRefresh(
                eq(planId),
                eq(guideId),
                eq(TrackingAlertService.TYPE_GEOFENCE_ENTER),
                eq("INFO"),
                eq("Xe đã đến: School"),
                any());
        verify(checkpointEventRepository, never()).save(org.mockito.ArgumentMatchers.argThat(
                e -> e != null && "DEPARTURE".equals(e.getEventType())));
        verify(trackingSseService).publishEvent(eq(planId), eq("checkpoint.updated"), any());
    }

    @Test
    void alreadyInsideDoesNotDuplicateArrival() {
        stubCurrentCheckpoint();
        stubActiveJourney();
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of());
        when(checkpointEventRepository.findByJourneyIdAndCheckpointIdAndEventType(
                journeyId, checkpointId, "ARRIVAL")).thenReturn(Optional.of(
                OperationCheckpointEvent.builder()
                        .eventType("ARRIVAL")
                        .source("GEOFENCE")
                        .checkpointId(checkpointId)
                        .build()));
        when(trackingAlertService.hasActive(planId, guideId, TrackingAlertService.TYPE_GEOFENCE_ENTER))
                .thenReturn(true);
        when(trackingAlertService.hasActive(planId, guideId, TrackingAlertService.TYPE_GEOFENCE_EXIT))
                .thenReturn(false);

        service.process(insideEvent());

        verify(checkpointEventRepository, never()).save(any());
        verify(trackingAlertService, never()).raiseOrRefresh(any(), any(), any(), any(), any(), any());
    }

    @Test
    void exitRaisesGeofenceExitWithoutDeparture() {
        stubCurrentCheckpoint();
        stubActiveJourney();
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of());
        when(checkpointEventRepository.findByJourneyIdAndCheckpointIdAndEventType(
                journeyId, checkpointId, "ARRIVAL")).thenReturn(Optional.of(
                OperationCheckpointEvent.builder()
                        .eventType("ARRIVAL")
                        .checkpointId(checkpointId)
                        .build()));
        when(trackingAlertService.hasActive(planId, guideId, TrackingAlertService.TYPE_GEOFENCE_ENTER))
                .thenReturn(true);
        when(trackingAlertService.hasActive(planId, guideId, TrackingAlertService.TYPE_GEOFENCE_EXIT))
                .thenReturn(false);

        service.process(farEvent());

        verify(trackingAlertService).raiseOrRefresh(
                eq(planId),
                eq(guideId),
                eq(TrackingAlertService.TYPE_GEOFENCE_EXIT),
                eq("WARNING"),
                eq("Xe đã rời vùng: School"),
                any());
        verify(checkpointEventRepository, never()).save(any());
    }

    @Test
    void skipWhenCheckpointHasNoCoordinates() {
        when(trackingQueryJdbcRepository.findCheckpointsByPlan(planId))
                .thenReturn(List.of(new CheckpointProgressRow(checkpointId, 1, "PICKUP", "School", null)));
        stubActiveJourney();
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of());
        when(trackingQueryJdbcRepository.findCheckpointGeo(planId, checkpointId))
                .thenReturn(Optional.of(new CheckpointGeoRow(checkpointId, "School", null, null)));

        service.process(insideEvent());

        verify(trackingAlertService, never()).raiseOrRefresh(any(), any(), any(), any(), any(), any());
    }

    private void stubCurrentCheckpoint() {
        when(trackingQueryJdbcRepository.findCheckpointsByPlan(planId))
                .thenReturn(List.of(new CheckpointProgressRow(checkpointId, 1, "PICKUP", "School", null)));
        when(trackingQueryJdbcRepository.findCheckpointGeo(planId, checkpointId))
                .thenReturn(Optional.of(new CheckpointGeoRow(checkpointId, "School", CP_LAT, CP_LNG)));
    }

    private void stubActiveJourney() {
        VehicleJourney journey = VehicleJourney.builder()
                .id(journeyId)
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .serviceDate(LocalDate.now())
                .status("IN_TRANSIT")
                .build();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
    }

    private TelemetryEvent insideEvent() {
        return TelemetryEvent.builder()
                .id(UUID.randomUUID())
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .tourGuideId(guideId)
                .eventType("POSITION")
                .latitude(BigDecimal.valueOf(CP_LAT))
                .longitude(BigDecimal.valueOf(CP_LNG))
                .recordedAt(Instant.now())
                .build();
    }

    private TelemetryEvent farEvent() {
        return TelemetryEvent.builder()
                .id(UUID.randomUUID())
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .tourGuideId(guideId)
                .eventType("POSITION")
                .latitude(BigDecimal.valueOf(21.5))
                .longitude(BigDecimal.valueOf(106.5))
                .recordedAt(Instant.now())
                .build();
    }
}
