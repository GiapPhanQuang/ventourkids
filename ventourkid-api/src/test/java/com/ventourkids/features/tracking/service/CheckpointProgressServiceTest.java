package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.config.GeofenceCheckpointProperties;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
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
                geofenceCheckpointProperties);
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
        when(jdbcTemplate.queryForList(contains("operation_plan_items"), eq(tourId), eq(checkpointId), eq(vehicleId)))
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
