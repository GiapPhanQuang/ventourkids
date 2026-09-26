package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.config.GeofenceCheckpointProperties;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
import com.ventourkids.features.tracking.dto.ManualCheckpointArrivalRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.CheckpointProgressRow;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import com.ventourkids.management.operationplan.service.OperationPlanExecutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CheckpointProgressServiceTest {

    @Mock private TrackingQueryJdbcRepository trackingQueryJdbcRepository;
    @Mock private VehicleJourneyRepository vehicleJourneyRepository;
    @Mock private OperationCheckpointEventRepository checkpointEventRepository;
    @Mock private VehicleJourneyService vehicleJourneyService;
    @Mock private OperationPlanExecutionService operationPlanExecutionService;
    @Mock private ObjectProvider<com.ventourkids.features.tourclosing.service.TourClosingService> tourClosingService;
    @Mock private GeofenceCheckpointProperties geofenceCheckpointProperties;
    @Mock private TrackingSseService trackingSseService;
    @Mock private TrackingAlertService trackingAlertService;
    @Mock private SameDestinationArrivalInheritance sameDestinationArrivalInheritance;

    private CheckpointProgressService service;

    private final UUID tourId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID journeyId = UUID.randomUUID();
    private final UUID checkpointId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CheckpointProgressService(
                trackingQueryJdbcRepository,
                vehicleJourneyRepository,
                checkpointEventRepository,
                vehicleJourneyService,
                operationPlanExecutionService,
                tourClosingService,
                geofenceCheckpointProperties,
                trackingSseService,
                trackingAlertService,
                sameDestinationArrivalInheritance,
                new ObjectMapper());
    }

    @Test
    void getProgressMarksArrivedWhenOnlyArrivalEventExists() {
        stubVehicleOnPlan();
        stubSingleCheckpointRow();
        VehicleJourney journey = activeJourney();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        Instant arrivedAt = Instant.parse("2026-08-06T07:30:00Z");
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of(
                OperationCheckpointEvent.builder()
                        .checkpointId(checkpointId)
                        .eventType("ARRIVAL")
                        .source("GEOFENCE")
                        .occurredAt(arrivedAt)
                        .build()));

        CheckpointProgressResponse progress = service.getProgress(tourId, vehicleId);

        assertEquals(checkpointId, progress.currentCheckpointId());
        assertEquals(1, progress.checkpoints().size());
        assertEquals("ARRIVED", progress.checkpoints().get(0).status());
        assertEquals(arrivedAt, progress.checkpoints().get(0).arrivedAt());
        assertNull(progress.checkpoints().get(0).completedAt());
    }

    @Test
    void getProgressMarksCompletedAfterDeparture() {
        stubVehicleOnPlan();
        stubSingleCheckpointRow();
        VehicleJourney journey = activeJourney();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        Instant completedAt = Instant.parse("2026-08-06T08:00:00Z");
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of(
                OperationCheckpointEvent.builder()
                        .checkpointId(checkpointId)
                        .eventType("ARRIVAL")
                        .occurredAt(Instant.parse("2026-08-06T07:30:00Z"))
                        .build(),
                OperationCheckpointEvent.builder()
                        .checkpointId(checkpointId)
                        .eventType("DEPARTURE")
                        .source("GUIDE")
                        .occurredAt(completedAt)
                        .build()));

        CheckpointProgressResponse progress = service.getProgress(tourId, vehicleId);

        assertNull(progress.currentCheckpointId());
        assertEquals("COMPLETED", progress.checkpoints().get(0).status());
        assertEquals(completedAt, progress.checkpoints().get(0).completedAt());
    }

    @Test
    void assertCheckpointActionsOpenRejectsNonCurrentCheckpoint() {
        UUID futureCheckpointId = UUID.randomUUID();
        stubVehicleOnPlan();
        stubTwoCheckpointRows(checkpointId, futureCheckpointId);
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of());

        AppException ex = assertThrows(AppException.class, () ->
                service.assertCheckpointActionsOpen(tourId, vehicleId, futureCheckpointId));
        assertEquals("CP_NOT_CURRENT", ex.getCode());
        assertTrue(ex.getMessage().contains("Chỉ thao tác mốc hiện tại"));
    }

    @Test
    void assertCheckpointActionsOpenAllowsCurrentCheckpoint() {
        stubVehicleOnPlan();
        stubSingleCheckpointRow();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of());

        assertDoesNotThrow(() ->
                service.assertCheckpointActionsOpen(tourId, vehicleId, checkpointId));
    }

    @Test
    void assertCheckpointActionsOpenAllowsLaterStopAtSameDestination() {
        UUID lunchId = UUID.randomUUID();
        UUID destinationId = UUID.randomUUID();
        stubVehicleOnPlan();
        stubTwoNormalCheckpointRows(checkpointId, lunchId, destinationId);
        VehicleJourney journey = activeJourney();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of(
                OperationCheckpointEvent.builder()
                        .checkpointId(checkpointId)
                        .eventType("ARRIVAL")
                        .occurredAt(Instant.parse("2026-08-06T09:00:00Z"))
                        .build()));

        assertDoesNotThrow(() ->
                service.assertCheckpointActionsOpen(tourId, vehicleId, lunchId));
    }

    @Test
    void completeCheckpointMovesJourneyToInTransitWhenAnotherStopRemains() {
        UUID nextId = UUID.randomUUID();
        stubVehicleOnPlan();
        stubCheckpointLookup();
        stubTwoCheckpointRows(checkpointId, nextId);
        VehicleJourney journey = activeJourney();
        journey.setStatus("AT_CHECKPOINT");
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointEventRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        Instant arrivedAt = Instant.parse("2026-08-06T07:30:00Z");
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(
                List.of(arrival(checkpointId, arrivedAt)),
                List.of(arrival(checkpointId, arrivedAt), departure(checkpointId, Instant.parse("2026-08-06T08:00:00Z"))));

        service.completeCheckpoint(UUID.randomUUID(), tourId, vehicleId, checkpointId);

        assertEquals("IN_TRANSIT", journey.getStatus());
        verify(vehicleJourneyRepository).save(journey);
    }

    @Test
    void completeCheckpointMarksArrivedWhenItineraryIsFinished() {
        stubVehicleOnPlan();
        stubCheckpointLookup();
        stubSingleCheckpointRow();
        VehicleJourney journey = activeJourney();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointEventRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        Instant arrivedAt = Instant.parse("2026-08-06T07:30:00Z");
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(
                List.of(arrival(checkpointId, arrivedAt)),
                List.of(arrival(checkpointId, arrivedAt), departure(checkpointId, Instant.parse("2026-08-06T08:00:00Z"))));

        service.completeCheckpoint(UUID.randomUUID(), tourId, vehicleId, checkpointId);

        assertEquals("ARRIVED", journey.getStatus());
        assertNotNull(journey.getArrivedAt());
        verify(vehicleJourneyRepository).save(journey);
    }

    @Test
    void completeCheckpointStaysAtCheckpointWhenNextStopSharesDestination() {
        UUID lunchId = UUID.randomUUID();
        UUID destinationId = UUID.randomUUID();
        stubVehicleOnPlan();
        when(trackingQueryJdbcRepository.findCheckpointByIdAndPlan(checkpointId, tourId))
                .thenReturn(Optional.of(new CheckpointProgressRow(checkpointId, 2, "NORMAL", "Visit FPT", destinationId)));
        when(trackingQueryJdbcRepository.findRequiredAttendancePlanItems(tourId, checkpointId, vehicleId))
                .thenReturn(List.of());
        stubTwoNormalCheckpointRows(checkpointId, lunchId, destinationId);
        VehicleJourney journey = activeJourney();
        journey.setStatus("AT_CHECKPOINT");
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointEventRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        Instant arrivedAt = Instant.parse("2026-08-06T09:00:00Z");
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(
                List.of(arrival(checkpointId, arrivedAt)),
                List.of(
                        arrival(checkpointId, arrivedAt),
                        departure(checkpointId, Instant.parse("2026-08-06T10:00:00Z")),
                        arrival(lunchId, arrivedAt)));

        service.completeCheckpoint(UUID.randomUUID(), tourId, vehicleId, checkpointId);

        assertEquals("AT_CHECKPOINT", journey.getStatus());
        verify(vehicleJourneyRepository, never()).save(journey);
    }

    @Test
    void completeCheckpointRequiresArrivalWhenConfigured() {
        when(geofenceCheckpointProperties.isRequireArrivalBeforeComplete()).thenReturn(true);
        stubVehicleOnPlan();
        stubSingleCheckpointRow();
        stubCheckpointLookup();
        VehicleJourney journey = activeJourney();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of());
        when(checkpointEventRepository.findByJourneyIdAndCheckpointIdAndEventType(
                journeyId, checkpointId, "ARRIVAL")).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () ->
                service.completeCheckpoint(UUID.randomUUID(), tourId, vehicleId, checkpointId));
        assertEquals("CP_ARRIVAL_REQUIRED", ex.getCode());
    }

    @Test
    void manualArrivalRecordsActorAndReasonWithoutChangingGps() {
        stubVehicleOnPlan();
        stubCheckpointLookup();
        VehicleJourney journey = activeJourney();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of());
        stubSingleCheckpointRow();

        service.recordManualArrival(
                UUID.randomUUID(), tourId, vehicleId, checkpointId,
                new ManualCheckpointArrivalRequest("GPS mất tín hiệu tại điểm đến"));

        var eventCaptor = org.mockito.ArgumentCaptor.forClass(OperationCheckpointEvent.class);
        verify(checkpointEventRepository).save(eventCaptor.capture());
        assertEquals("ARRIVAL", eventCaptor.getValue().getEventType());
        assertEquals("GUIDE_MANUAL", eventCaptor.getValue().getSource());
        assertEquals("GPS mất tín hiệu tại điểm đến", eventCaptor.getValue().getManualReason());
        assertNull(eventCaptor.getValue().getTelemetryEventId());
        assertEquals("AT_CHECKPOINT", journey.getStatus());
        verify(sameDestinationArrivalInheritance).inheritFollowingArrivals(
                eq(tourId), eq(journey), eq(checkpointId), any(), any());
        verify(trackingSseService).publishEvent(eq(tourId), eq("checkpoint.updated"), any());
    }

    @Test
    void markActivityDonePersistsGuideEvent() {
        UUID dest = UUID.randomUUID();
        stubVehicleOnPlan();
        stubTwoNormalCheckpointRows(checkpointId, UUID.randomUUID(), dest);
        when(trackingQueryJdbcRepository.findCheckpointByIdAndPlan(checkpointId, tourId))
                .thenReturn(Optional.of(new CheckpointProgressRow(checkpointId, 2, "NORMAL", "Visit FPT", dest)));
        VehicleJourney journey = activeJourney();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of(
                OperationCheckpointEvent.builder()
                        .checkpointId(checkpointId)
                        .eventType("ARRIVAL")
                        .occurredAt(Instant.parse("2026-08-06T09:00:00Z"))
                        .build()));
        when(checkpointEventRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());

        CheckpointProgressResponse progress = service.markActivityDone(
                UUID.randomUUID(), tourId, vehicleId, checkpointId);

        var eventCaptor = org.mockito.ArgumentCaptor.forClass(OperationCheckpointEvent.class);
        verify(checkpointEventRepository).save(eventCaptor.capture());
        assertEquals(CheckpointProgressService.EVENT_ACTIVITY_DONE, eventCaptor.getValue().getEventType());
        assertEquals("GUIDE", eventCaptor.getValue().getSource());
        assertEquals("ARRIVED", progress.checkpoints().get(0).status());
    }

    @Test
    void markActivityDoneRejectsPickup() {
        stubVehicleOnPlan();
        stubCheckpointLookup();

        AppException ex = assertThrows(AppException.class, () ->
                service.markActivityDone(UUID.randomUUID(), tourId, vehicleId, checkpointId));
        assertEquals("CP_ACTIVITY_NOT_APPLICABLE", ex.getCode());
    }

    private void stubVehicleOnPlan() {
        when(trackingQueryJdbcRepository.countVehicleOnPlan(vehicleId, tourId)).thenReturn(1);
    }

    private void stubSingleCheckpointRow() {
        when(trackingQueryJdbcRepository.findCheckpointsByPlan(tourId))
                .thenReturn(List.of(new CheckpointProgressRow(checkpointId, 1, "PICKUP", "School", null)));
    }

    private void stubTwoNormalCheckpointRows(UUID firstId, UUID secondId, UUID destinationId) {
        when(trackingQueryJdbcRepository.findCheckpointsByPlan(tourId))
                .thenReturn(List.of(
                        new CheckpointProgressRow(firstId, 2, "NORMAL", "Visit FPT", destinationId),
                        new CheckpointProgressRow(secondId, 3, "NORMAL", "Lunch FPT", destinationId)));
    }

    private void stubTwoCheckpointRows(UUID firstId, UUID secondId) {
        when(trackingQueryJdbcRepository.findCheckpointsByPlan(tourId))
                .thenReturn(List.of(
                        new CheckpointProgressRow(firstId, 1, "PICKUP", "School", null),
                        new CheckpointProgressRow(secondId, 2, "NORMAL", "Museum", null)));
    }

    private void stubCheckpointLookup() {
        when(trackingQueryJdbcRepository.findCheckpointByIdAndPlan(checkpointId, tourId))
                .thenReturn(Optional.of(new CheckpointProgressRow(checkpointId, 1, "PICKUP", "School", null)));
        lenient().when(trackingQueryJdbcRepository.findRequiredAttendancePlanItems(tourId, checkpointId, vehicleId))
                .thenReturn(List.of());
    }

    private static OperationCheckpointEvent arrival(UUID checkpointId, Instant occurredAt) {
        return OperationCheckpointEvent.builder()
                .checkpointId(checkpointId)
                .eventType("ARRIVAL")
                .occurredAt(occurredAt)
                .build();
    }

    private static OperationCheckpointEvent departure(UUID checkpointId, Instant occurredAt) {
        return OperationCheckpointEvent.builder()
                .checkpointId(checkpointId)
                .eventType("DEPARTURE")
                .source("GUIDE")
                .occurredAt(occurredAt)
                .build();
    }

    private VehicleJourney activeJourney() {
        return VehicleJourney.builder()
                .id(journeyId)
                .operationPlanId(tourId)
                .operationVehicleId(vehicleId)
                .serviceDate(LocalDate.now())
                .status("IN_TRANSIT")
                .build();
    }
}
