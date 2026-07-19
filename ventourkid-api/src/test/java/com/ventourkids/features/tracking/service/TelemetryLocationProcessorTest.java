package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TelemetryEventType;
import com.ventourkids.features.tracking.entity.TelemetryQualityStatus;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.LatestTrackerLocation;
import com.ventourkids.features.tracking.entity.OperationTrackingPolicy;
import com.ventourkids.features.tracking.entity.TrackingAlertType;
import com.ventourkids.features.tracking.entity.TrackingAlertSeverity;
import com.ventourkids.features.tracking.repository.LatestTrackerLocationRepository;
import com.ventourkids.features.tracking.repository.OperationCheckpointRepository;
import com.ventourkids.features.tracking.repository.OperationTrackingPolicyRepository;
import com.ventourkids.features.tracking.repository.OperationVehicleRosterRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingGeofenceStateRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for TelemetryLocationProcessor focusing on:
 *  1. Offline buffer (isBuffered=true) – should NOT clear OFFLINE alert
 *  2. Stop-too-long anomaly detection
 *  3. Speeding anomaly detection
 */
class TelemetryLocationProcessorTest {

    // ── Mocks ────────────────────────────────────────────────────────────────────
    private TelemetryEventRepository telemetryRepository;
    private TrackerAssignmentRepository assignmentRepository;
    private LatestTrackerLocationRepository latestRepository;
    private OperationTrackingPolicyRepository policyRepository;
    private OperationCheckpointRepository checkpointRepository;
    private TrackingGeofenceStateRepository geofenceStateRepository;
    private OperationVehicleRosterRepository vehicleRosterRepository;
    private TrackingOperationAccessRepository accessRepository;
    private VehicleJourneyRepository journeyRepository;
    private TrackingAlertService alertService;
    private TrackingRealtimeEventPublisher realtimePublisher;
    private ApplicationEventPublisher eventPublisher;

    private TelemetryLocationProcessor processor;

    // ── Shared test data ─────────────────────────────────────────────────────────
    private static final UUID OPERATION_PLAN_ID = UUID.randomUUID();
    private static final UUID ASSIGNMENT_ID = UUID.randomUUID();
    private static final UUID DEVICE_ID = UUID.randomUUID();
    private static final UUID VEHICLE_ID = UUID.randomUUID();
    private static final BigDecimal BASE_LAT = new BigDecimal("21.028511");
    private static final BigDecimal BASE_LNG = new BigDecimal("105.804817");

    @BeforeEach
    void setUp() {
        telemetryRepository = mock(TelemetryEventRepository.class);
        assignmentRepository = mock(TrackerAssignmentRepository.class);
        latestRepository = mock(LatestTrackerLocationRepository.class);
        policyRepository = mock(OperationTrackingPolicyRepository.class);
        checkpointRepository = mock(OperationCheckpointRepository.class);
        geofenceStateRepository = mock(TrackingGeofenceStateRepository.class);
        vehicleRosterRepository = mock(OperationVehicleRosterRepository.class);
        accessRepository = mock(TrackingOperationAccessRepository.class);
        journeyRepository = mock(VehicleJourneyRepository.class);
        alertService = mock(TrackingAlertService.class);
        realtimePublisher = mock(TrackingRealtimeEventPublisher.class);
        eventPublisher = mock(ApplicationEventPublisher.class);

        processor = new TelemetryLocationProcessor(
                telemetryRepository, assignmentRepository, latestRepository,
                policyRepository, checkpointRepository, geofenceStateRepository,
                vehicleRosterRepository, accessRepository, journeyRepository,
                alertService, realtimePublisher, eventPublisher, new ObjectMapper());

        // Default: no checkpoints (prevents NullPointerException in geofence evaluation)
        when(checkpointRepository.findByOperationPlanIdOrderBySequenceNo(any())).thenReturn(Collections.emptyList());
    }

    // ── 1. Offline buffer tests ───────────────────────────────────────────────────

    @Nested
    class OfflineBufferBehaviour {

        @Test
        void bufferedEventShouldNotClearOfflineAlert() {
            TelemetryEvent event = buildPositionEvent(true);
            TrackerAssignment assignment = buildAssignment();

            when(telemetryRepository.findById(event.getId())).thenReturn(Optional.of(event));
            when(assignmentRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.of(assignment));
            when(latestRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.empty());
            when(policyRepository.findById(OPERATION_PLAN_ID)).thenReturn(Optional.of(defaultPolicy()));
            when(telemetryRepository.findTop3ByDeviceAndEventTypeAndQualityStatusInOrderByRecordedAtDesc(
                    any(), any(), any())).thenReturn(List.of(event));
            when(journeyRepository.findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(
                    any(), any())).thenReturn(Optional.empty());
            when(telemetryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
            when(latestRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

            processor.processById(event.getId());

            // Buffered events MUST NOT clear the OFFLINE alert — device is still physically offline
            verify(alertService, never()).resolveByDedupe(
                    eq(TrackingAlertType.OFFLINE), any(), any(), any());
        }

        @Test
        void liveEventShouldClearOfflineAlert() {
            TelemetryEvent event = buildPositionEvent(false); // NOT buffered
            TrackerAssignment assignment = buildAssignment();

            when(telemetryRepository.findById(event.getId())).thenReturn(Optional.of(event));
            when(assignmentRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.of(assignment));
            when(latestRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.empty());
            when(policyRepository.findById(OPERATION_PLAN_ID)).thenReturn(Optional.of(defaultPolicy()));
            when(telemetryRepository.findTop3ByDeviceAndEventTypeAndQualityStatusInOrderByRecordedAtDesc(
                    any(), any(), any())).thenReturn(List.of(event));
            when(journeyRepository.findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(
                    any(), any())).thenReturn(Optional.empty());
            when(telemetryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
            when(latestRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

            processor.processById(event.getId());

            // Live telemetry MUST clear the OFFLINE alert
            verify(alertService).resolveByDedupe(
                    eq(TrackingAlertType.OFFLINE), eq(ASSIGNMENT_ID), any(), any());
        }

        @Test
        void alreadyProcessedEventIsSkipped() {
            TelemetryEvent event = buildPositionEvent(false);
            event.setProcessedAt(Instant.now()); // mark already processed

            when(telemetryRepository.findById(event.getId())).thenReturn(Optional.of(event));

            processor.processById(event.getId());

            verifyNoInteractions(alertService, latestRepository, realtimePublisher);
        }
    }

    // ── 2. Stop-too-long anomaly ─────────────────────────────────────────────────

    @Nested
    class StopTooLongAnomaly {

        @Test
        void vehicleStoppedLongerThanThresholdOutsideCheckpointOpensAlert() {
            OperationTrackingPolicy policy = defaultPolicy();
            policy.setStopSeconds(300); // 5 min threshold

            TelemetryEvent event = buildPositionEvent(false);
            TrackerAssignment assignment = buildAssignment();

            // Build a series of samples where the vehicle hasn't moved
            Instant baseTime = Instant.now().minusSeconds(310);
            List<TelemetryEvent> stoppedSamples = buildStoppedSamples(baseTime, 6, event.getDevice());

            when(telemetryRepository.findById(event.getId())).thenReturn(Optional.of(event));
            when(assignmentRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.of(assignment));
            when(latestRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.empty());
            when(policyRepository.findById(OPERATION_PLAN_ID)).thenReturn(Optional.of(policy));
            when(telemetryRepository.findTop3ByDeviceAndEventTypeAndQualityStatusInOrderByRecordedAtDesc(
                    any(), any(), any())).thenReturn(stoppedSamples.stream().limit(3).toList());
            when(journeyRepository.findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(
                    any(), any())).thenReturn(Optional.of(buildJourney("IN_TRANSIT")));
            when(telemetryRepository.findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(
                    any(), any(), any())).thenReturn(stoppedSamples);
            when(telemetryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(latestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            processor.processById(event.getId());

            verify(alertService).openOrUpdate(
                    eq(OPERATION_PLAN_ID), eq(ASSIGNMENT_ID), any(),
                    eq(TrackingAlertType.STOP_TOO_LONG), eq(TrackingAlertSeverity.WARNING),
                    any(), any(), any(), any());
        }

        @Test
        void vehicleMovingDoesNotOpenStopAlert() {
            OperationTrackingPolicy policy = defaultPolicy();
            policy.setStopSeconds(300);

            TelemetryEvent event = buildPositionEvent(false);
            event.setDerivedSpeedKph(new BigDecimal("45.0")); // clearly moving
            TrackerAssignment assignment = buildAssignment();

            // Samples with different locations → not stopped
            List<TelemetryEvent> movingSamples = buildMovingSamples(6, event.getDevice());

            when(telemetryRepository.findById(event.getId())).thenReturn(Optional.of(event));
            when(assignmentRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.of(assignment));
            when(latestRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.empty());
            when(policyRepository.findById(OPERATION_PLAN_ID)).thenReturn(Optional.of(policy));
            when(telemetryRepository.findTop3ByDeviceAndEventTypeAndQualityStatusInOrderByRecordedAtDesc(
                    any(), any(), any())).thenReturn(movingSamples.stream().limit(3).toList());
            when(journeyRepository.findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(
                    any(), any())).thenReturn(Optional.of(buildJourney("IN_TRANSIT")));
            when(telemetryRepository.findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(
                    any(), any(), any())).thenReturn(movingSamples);
            when(telemetryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(latestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            processor.processById(event.getId());

            verify(alertService, never()).openOrUpdate(
                    any(), any(), any(),
                    eq(TrackingAlertType.STOP_TOO_LONG), any(), any(), any(), any(), any());
            verify(alertService).resolveByDedupe(
                    eq(TrackingAlertType.STOP_TOO_LONG), any(), any(), any());
        }
    }

    // ── 3. Speeding anomaly ───────────────────────────────────────────────────────

    @Nested
    class SpeedingAnomaly {

        @Test
        void threeConsecutiveSpeedingSamplesOpenAlert() {
            OperationTrackingPolicy policy = defaultPolicy();
            // Default speed limit is 80 kph in defaultPolicy()

            TelemetryEvent event = buildPositionEvent(false);
            event.setDerivedSpeedKph(new BigDecimal("95.0"));
            TrackerAssignment assignment = buildAssignment();

            TelemetryEvent s1 = buildSpeedSample(new BigDecimal("92.0"), event.getDevice());
            TelemetryEvent s2 = buildSpeedSample(new BigDecimal("90.0"), event.getDevice());
            TelemetryEvent s3 = buildSpeedSample(new BigDecimal("88.0"), event.getDevice());

            when(telemetryRepository.findById(event.getId())).thenReturn(Optional.of(event));
            when(assignmentRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.of(assignment));
            when(latestRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.empty());
            when(policyRepository.findById(OPERATION_PLAN_ID)).thenReturn(Optional.of(policy));
            when(telemetryRepository.findTop3ByDeviceAndEventTypeAndQualityStatusInOrderByRecordedAtDesc(
                    any(), any(), any())).thenReturn(List.of(s1, s2, s3));
            when(journeyRepository.findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(
                    any(), any())).thenReturn(Optional.empty());
            when(telemetryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(latestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            processor.processById(event.getId());

            verify(alertService).openOrUpdate(
                    eq(OPERATION_PLAN_ID), eq(ASSIGNMENT_ID), any(),
                    eq(TrackingAlertType.SPEEDING), eq(TrackingAlertSeverity.WARNING),
                    any(), any(), any(), any());
        }

        @Test
        void twoSpeedingSamplesAreInsufficientToOpenAlert() {
            OperationTrackingPolicy policy = defaultPolicy();

            TelemetryEvent event = buildPositionEvent(false);
            event.setDerivedSpeedKph(new BigDecimal("95.0"));
            TrackerAssignment assignment = buildAssignment();

            TelemetryEvent s1 = buildSpeedSample(new BigDecimal("92.0"), event.getDevice());
            TelemetryEvent s2 = buildSpeedSample(new BigDecimal("90.0"), event.getDevice());
            // Only 2 samples — not enough

            when(telemetryRepository.findById(event.getId())).thenReturn(Optional.of(event));
            when(assignmentRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.of(assignment));
            when(latestRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.empty());
            when(policyRepository.findById(OPERATION_PLAN_ID)).thenReturn(Optional.of(policy));
            when(telemetryRepository.findTop3ByDeviceAndEventTypeAndQualityStatusInOrderByRecordedAtDesc(
                    any(), any(), any())).thenReturn(List.of(s1, s2));
            when(journeyRepository.findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(
                    any(), any())).thenReturn(Optional.empty());
            when(telemetryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(latestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            processor.processById(event.getId());

            verify(alertService, never()).openOrUpdate(
                    any(), any(), any(),
                    eq(TrackingAlertType.SPEEDING), any(), any(), any(), any(), any());
        }

        @Test
        void impausibleJumpIsMarkedOutlierAndNotProcessedFurther() {
            // Derived speed > 160 kph → IMPOSSIBLE_JUMP
            TelemetryEvent event = buildPositionEvent(false);
            // Place the event very far from the previous location
            event.setLatitude(new BigDecimal("21.5"));  // ~50 km jump in 30s → > 160 kph
            TrackerAssignment assignment = buildAssignment();

            LatestTrackerLocation previous = new LatestTrackerLocation();
            previous.setAssignmentId(ASSIGNMENT_ID);
            previous.setLatitude(BASE_LAT);
            previous.setLongitude(BASE_LNG);
            previous.setRecordedAt(event.getRecordedAt().minusSeconds(30));

            when(telemetryRepository.findById(event.getId())).thenReturn(Optional.of(event));
            when(assignmentRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.of(assignment));
            when(latestRepository.findById(ASSIGNMENT_ID)).thenReturn(Optional.of(previous));
            when(policyRepository.findById(OPERATION_PLAN_ID)).thenReturn(Optional.of(defaultPolicy()));
            when(telemetryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            processor.processById(event.getId());

            ArgumentCaptor<TelemetryEvent> captor = ArgumentCaptor.forClass(TelemetryEvent.class);
            verify(telemetryRepository).save(captor.capture());
            assertThat(captor.getValue().getQualityStatus()).isEqualTo(TelemetryQualityStatus.OUTLIER);
            // Should not trigger speeding or stop alerts
            verify(alertService, never()).openOrUpdate(any(), any(), any(),
                    eq(TrackingAlertType.SPEEDING), any(), any(), any(), any(), any());
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────────

    private TelemetryEvent buildPositionEvent(boolean buffered) {
        GpsDevice device = new GpsDevice();
        device.setId(DEVICE_ID);

        TelemetryEvent event = new TelemetryEvent();
        event.setId(UUID.randomUUID());
        event.setDevice(device);
        event.setAssignmentId(ASSIGNMENT_ID);
        event.setEventType(TelemetryEventType.POSITION);
        event.setLatitude(BASE_LAT);
        event.setLongitude(BASE_LNG);
        event.setAccuracyMeters(new BigDecimal("5.0"));
        event.setSpeedKph(new BigDecimal("0.0"));
        event.setDerivedSpeedKph(new BigDecimal("0.0"));
        event.setBuffered(buffered);
        event.setQualityStatus(TelemetryQualityStatus.UNPROCESSED);
        event.setRecordedAt(Instant.now());
        event.setReceivedAt(Instant.now());
        return event;
    }

    private TrackerAssignment buildAssignment() {
        TrackerAssignment assignment = new TrackerAssignment();
        assignment.setId(ASSIGNMENT_ID);
        assignment.setOperationPlanId(OPERATION_PLAN_ID);
        assignment.setTargetType(AssignmentTargetType.VEHICLE);
        assignment.setActive(true);
        assignment.setOperationVehicleId(VEHICLE_ID);
        return assignment;
    }

    private OperationTrackingPolicy defaultPolicy() {
        OperationTrackingPolicy policy = new OperationTrackingPolicy();
        policy.setOperationPlanId(OPERATION_PLAN_ID);
        policy.setSpeedLimitKph(new BigDecimal("80"));
        policy.setStopSeconds(300);
        policy.setSelectedStudentRadiusMeters(100);
        return policy;
    }

    private com.ventourkids.features.tracking.entity.VehicleJourney buildJourney(String status) {
        com.ventourkids.features.tracking.entity.VehicleJourney journey =
                new com.ventourkids.features.tracking.entity.VehicleJourney();
        journey.setOperationVehicleId(VEHICLE_ID);
        journey.setStatus(status);
        return journey;
    }

    private List<TelemetryEvent> buildStoppedSamples(Instant baseTime, int count, GpsDevice device) {
        List<TelemetryEvent> samples = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            TelemetryEvent s = new TelemetryEvent();
            s.setId(UUID.randomUUID());
            s.setDevice(device);
            s.setAssignmentId(ASSIGNMENT_ID);
            s.setEventType(TelemetryEventType.POSITION);
            s.setLatitude(BASE_LAT);  // same location = stopped
            s.setLongitude(BASE_LNG);
            s.setQualityStatus(TelemetryQualityStatus.ACCEPTED);
            s.setDerivedSpeedKph(new BigDecimal("1.0")); // < 3 kph threshold
            s.setRecordedAt(baseTime.plusSeconds((long) i * 30));
            samples.add(s);
        }
        return samples;
    }

    private List<TelemetryEvent> buildMovingSamples(int count, GpsDevice device) {
        List<TelemetryEvent> samples = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            TelemetryEvent s = new TelemetryEvent();
            s.setId(UUID.randomUUID());
            s.setDevice(device);
            s.setAssignmentId(ASSIGNMENT_ID);
            s.setEventType(TelemetryEventType.POSITION);
            // Slightly different locations to simulate movement
            s.setLatitude(BASE_LAT.add(new BigDecimal("0.001").multiply(BigDecimal.valueOf(i))));
            s.setLongitude(BASE_LNG.add(new BigDecimal("0.001").multiply(BigDecimal.valueOf(i))));
            s.setQualityStatus(TelemetryQualityStatus.ACCEPTED);
            s.setDerivedSpeedKph(new BigDecimal("45.0")); // > 3 kph → moving
            s.setRecordedAt(Instant.now().minusSeconds((long) (count - i) * 30));
            samples.add(s);
        }
        return samples;
    }

    private TelemetryEvent buildSpeedSample(BigDecimal speedKph, GpsDevice device) {
        TelemetryEvent s = new TelemetryEvent();
        s.setId(UUID.randomUUID());
        s.setDevice(device);
        s.setAssignmentId(ASSIGNMENT_ID);
        s.setEventType(TelemetryEventType.POSITION);
        s.setLatitude(BASE_LAT);
        s.setLongitude(BASE_LNG);
        s.setQualityStatus(TelemetryQualityStatus.ACCEPTED);
        s.setDerivedSpeedKph(speedKph);
        s.setRecordedAt(Instant.now().minusSeconds(30));
        return s;
    }
}
