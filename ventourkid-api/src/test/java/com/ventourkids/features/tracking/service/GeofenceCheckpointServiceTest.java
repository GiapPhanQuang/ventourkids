package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.config.GeofenceCheckpointProperties;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GeofenceCheckpointServiceTest {

    @Mock private GeofenceCheckpointProperties properties;
    @Mock private CheckpointProgressService checkpointProgressService;
    @Mock private VehicleJourneyService vehicleJourneyService;
    @Mock private VehicleJourneyRepository vehicleJourneyRepository;
    @Mock private OperationCheckpointEventRepository checkpointEventRepository;
    @Mock private TrackingSseService trackingSseService;

    private GeofenceCheckpointService service;

    private final UUID planId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID journeyId = UUID.randomUUID();
    private final UUID checkpointId = UUID.randomUUID();
    private final UUID telemetryId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new GeofenceCheckpointService(
                properties,
                checkpointProgressService,
                vehicleJourneyService,
                vehicleJourneyRepository,
                checkpointEventRepository,
                trackingSseService,
                new ObjectMapper());
    }

    @Test
    void skipsWhenFeatureDisabled() {
        when(properties.isEnabled()).thenReturn(false);
        assertFalse(service.recordArrivalIfEligible(
                vehicleAssignment(), device(), telemetryEvent(), checkpoint()));
        verifyNoInteractions(checkpointEventRepository);
    }

    @Test
    void skipsNonVehicleAssignment() {
        when(properties.isEnabled()).thenReturn(true);
        TrackerAssignment student = TrackerAssignment.builder()
                .targetType("SELECTED_STUDENT")
                .operationPlanId(planId)
                .build();
        assertFalse(service.recordArrivalIfEligible(student, device(), telemetryEvent(), checkpoint()));
    }

    @Test
    void recordsArrivalForCurrentCheckpoint() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.isRequireCurrentCheckpoint()).thenReturn(true);

        VehicleJourney journey = VehicleJourney.builder()
                .id(journeyId)
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .serviceDate(LocalDate.now())
                .status("IN_TRANSIT")
                .build();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointProgressService.getProgress(planId, vehicleId)).thenReturn(
                new CheckpointProgressResponse(
                        planId, vehicleId, journeyId, checkpointId, "Stop A", null, null,
                        List.of()));
        when(checkpointEventRepository.existsByIdempotencyKey(anyString())).thenReturn(false);
        when(checkpointEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Instant recordedAt = Instant.parse("2026-08-06T07:30:00Z");
        TelemetryEvent event = telemetryEvent();
        event.setRecordedAt(recordedAt);

        assertTrue(service.recordArrivalIfEligible(
                vehicleAssignment(), device(), event, checkpoint()));

        ArgumentCaptor<OperationCheckpointEvent> captor = ArgumentCaptor.forClass(OperationCheckpointEvent.class);
        verify(checkpointEventRepository).save(captor.capture());
        OperationCheckpointEvent saved = captor.getValue();
        assertEquals("ARRIVAL", saved.getEventType());
        assertEquals("GEOFENCE", saved.getSource());
        assertEquals(checkpointId, saved.getCheckpointId());
        assertEquals(telemetryId, saved.getTelemetryEventId());
        verify(trackingSseService).publishEvent(eq(planId), eq("checkpoint.updated"), any());
        verify(vehicleJourneyRepository).save(argThat(j -> "AT_CHECKPOINT".equals(j.getStatus())));
    }

    @Test
    void skipsWrongCheckpointOrder() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.isRequireCurrentCheckpoint()).thenReturn(true);

        UUID otherCheckpoint = UUID.randomUUID();
        VehicleJourney journey = VehicleJourney.builder()
                .id(journeyId)
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .status("IN_TRANSIT")
                .build();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointProgressService.getProgress(planId, vehicleId)).thenReturn(
                new CheckpointProgressResponse(
                        planId, vehicleId, journeyId, otherCheckpoint, "Other", null, null,
                        List.of()));

        assertFalse(service.recordArrivalIfEligible(
                vehicleAssignment(), device(), telemetryEvent(), checkpoint()));
        verify(checkpointEventRepository, never()).save(any());
    }

    @Test
    void idempotentWhenArrivalAlreadyRecorded() {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.isRequireCurrentCheckpoint()).thenReturn(true);

        VehicleJourney journey = VehicleJourney.builder()
                .id(journeyId)
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .status("IN_TRANSIT")
                .build();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointProgressService.getProgress(planId, vehicleId)).thenReturn(
                new CheckpointProgressResponse(
                        planId, vehicleId, journeyId, checkpointId, "Stop A", null, null,
                        List.of()));
        when(checkpointEventRepository.existsByIdempotencyKey(anyString())).thenReturn(true);

        assertFalse(service.recordArrivalIfEligible(
                vehicleAssignment(), device(), telemetryEvent(), checkpoint()));
        verify(checkpointEventRepository, never()).save(any());
    }

    private TrackerAssignment vehicleAssignment() {
        return TrackerAssignment.builder()
                .targetType("VEHICLE")
                .operationPlanId(planId)
                .operationVehicleId(vehicleId)
                .build();
    }

    private GpsDevice device() {
        return GpsDevice.builder().deviceCode("GPS-001").build();
    }

    private TelemetryEvent telemetryEvent() {
        return TelemetryEvent.builder()
                .id(telemetryId)
                .latitude(new BigDecimal("10.7626"))
                .longitude(new BigDecimal("106.6601"))
                .recordedAt(Instant.now())
                .eventType("POSITION")
                .build();
    }

    private OperationCheckpoint checkpoint() {
        OperationCheckpoint cp = new OperationCheckpoint();
        cp.setId(checkpointId);
        cp.setName("Stop A");
        cp.setLatitude(10.7626);
        cp.setLongitude(106.6601);
        return cp;
    }
}
