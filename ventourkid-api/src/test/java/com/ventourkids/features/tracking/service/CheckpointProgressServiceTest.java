package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.config.GeofenceCheckpointProperties;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
import com.ventourkids.features.tracking.dto.ManualCheckpointArrivalRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import com.ventourkids.management.operationplan.service.OperationPlanExecutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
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

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private VehicleJourneyRepository vehicleJourneyRepository;
    @Mock private OperationCheckpointEventRepository checkpointEventRepository;
    @Mock private VehicleJourneyService vehicleJourneyService;
    @Mock private OperationPlanExecutionService operationPlanExecutionService;
    @Mock private ObjectProvider<com.ventourkids.features.tourclosing.service.TourClosingService> tourClosingService;
    @Mock private GeofenceCheckpointProperties geofenceCheckpointProperties;
    @Mock private TrackingSseService trackingSseService;

    private CheckpointProgressService service;

    private final UUID tourId = UUID.randomUUID();
    private final UUID vehicleId = UUID.randomUUID();
    private final UUID journeyId = UUID.randomUUID();
    private final UUID checkpointId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CheckpointProgressService(
                jdbcTemplate,
                vehicleJourneyRepository,
                checkpointEventRepository,
                vehicleJourneyService,
                operationPlanExecutionService,
                tourClosingService,
                geofenceCheckpointProperties,
                trackingSseService,
                new ObjectMapper());
    }

    @Test
    void getProgressMarksArrivedWhenOnlyArrivalEventExists() throws Exception {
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
    void getProgressMarksCompletedAfterDeparture() throws Exception {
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
    void assertCheckpointActionsOpenRejectsNonCurrentCheckpoint() throws Exception {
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
    void assertCheckpointActionsOpenAllowsCurrentCheckpoint() throws Exception {
        stubVehicleOnPlan();
        stubSingleCheckpointRow();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of());

        assertDoesNotThrow(() ->
                service.assertCheckpointActionsOpen(tourId, vehicleId, checkpointId));
    }

    @Test
    void assertCheckpointActionsOpenAllowsLaterStopAtSameDestination() throws Exception {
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
    void completeCheckpointRequiresArrivalWhenConfigured() throws Exception {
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
    void manualArrivalRecordsActorAndReasonWithoutChangingGps() throws Exception {
        stubVehicleOnPlan();
        stubSingleCheckpointRow();
        stubCheckpointLookup();
        VehicleJourney journey = activeJourney();
        when(vehicleJourneyRepository.findByOperationVehicleId(vehicleId)).thenReturn(List.of(journey));
        when(checkpointEventRepository.findByJourneyId(journeyId)).thenReturn(List.of());

        service.recordManualArrival(
                UUID.randomUUID(), tourId, vehicleId, checkpointId,
                new ManualCheckpointArrivalRequest("GPS mất tín hiệu tại điểm đến"));

        var eventCaptor = org.mockito.ArgumentCaptor.forClass(OperationCheckpointEvent.class);
        verify(checkpointEventRepository).save(eventCaptor.capture());
        assertEquals("ARRIVAL", eventCaptor.getValue().getEventType());
        assertEquals("GUIDE_MANUAL", eventCaptor.getValue().getSource());
        assertEquals("GPS mất tín hiệu tại điểm đến", eventCaptor.getValue().getManualReason());
        assertNull(eventCaptor.getValue().getTelemetryEventId());
        verify(trackingSseService).publishEvent(eq(tourId), eq("checkpoint.updated"), any());
    }

    private void stubVehicleOnPlan() {
        when(jdbcTemplate.queryForObject(contains("count(*)"), eq(Integer.class), eq(vehicleId), eq(tourId)))
                .thenReturn(1);
    }

    private void stubSingleCheckpointRow() throws Exception {
        when(jdbcTemplate.query(contains("operation_checkpoints"), any(RowMapper.class), eq(tourId)))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    RowMapper<Object> mapper = (RowMapper<Object>) invocation.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(checkpointId);
                    when(rs.getInt("sort_order")).thenReturn(1);
                    when(rs.getString("kind")).thenReturn("PICKUP");
                    when(rs.getString("name")).thenReturn("School");
                    return List.of(mapper.mapRow(rs, 0));
                });
    }

    private void stubTwoNormalCheckpointRows(
            UUID firstId, UUID secondId, UUID destinationId) throws Exception {
        when(jdbcTemplate.query(contains("operation_checkpoints"), any(RowMapper.class), eq(tourId)))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    RowMapper<Object> mapper = (RowMapper<Object>) invocation.getArgument(1);
                    ResultSet first = mock(ResultSet.class);
                    when(first.getObject("id", UUID.class)).thenReturn(firstId);
                    when(first.getInt("sort_order")).thenReturn(2);
                    when(first.getString("kind")).thenReturn("NORMAL");
                    when(first.getString("name")).thenReturn("Visit FPT");
                    when(first.getObject("destination_id", UUID.class)).thenReturn(destinationId);
                    ResultSet second = mock(ResultSet.class);
                    when(second.getObject("id", UUID.class)).thenReturn(secondId);
                    when(second.getInt("sort_order")).thenReturn(3);
                    when(second.getString("kind")).thenReturn("NORMAL");
                    when(second.getString("name")).thenReturn("Lunch FPT");
                    when(second.getObject("destination_id", UUID.class)).thenReturn(destinationId);
                    return List.of(mapper.mapRow(first, 0), mapper.mapRow(second, 1));
                });
    }

    private void stubTwoCheckpointRows(UUID firstId, UUID secondId) throws Exception {
        when(jdbcTemplate.query(contains("operation_checkpoints"), any(RowMapper.class), eq(tourId)))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    RowMapper<Object> mapper = (RowMapper<Object>) invocation.getArgument(1);
                    ResultSet first = mock(ResultSet.class);
                    when(first.getObject("id", UUID.class)).thenReturn(firstId);
                    when(first.getInt("sort_order")).thenReturn(1);
                    when(first.getString("kind")).thenReturn("PICKUP");
                    when(first.getString("name")).thenReturn("School");
                    ResultSet second = mock(ResultSet.class);
                    when(second.getObject("id", UUID.class)).thenReturn(secondId);
                    when(second.getInt("sort_order")).thenReturn(2);
                    when(second.getString("kind")).thenReturn("NORMAL");
                    when(second.getString("name")).thenReturn("Museum");
                    return List.of(mapper.mapRow(first, 0), mapper.mapRow(second, 1));
                });
    }

    private void stubCheckpointLookup() throws Exception {
        when(jdbcTemplate.query(contains("WHERE id = ?"), any(RowMapper.class), eq(checkpointId), eq(tourId)))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    RowMapper<Object> mapper = (RowMapper<Object>) invocation.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(checkpointId);
                    when(rs.getInt("sort_order")).thenReturn(1);
                    when(rs.getString("kind")).thenReturn("PICKUP");
                    when(rs.getString("name")).thenReturn("School");
                    return List.of(mapper.mapRow(rs, 0));
                });
        lenient().when(jdbcTemplate.queryForList(contains("operation_plan_items"), eq(tourId), eq(checkpointId), eq(vehicleId)))
                .thenReturn(List.of());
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
