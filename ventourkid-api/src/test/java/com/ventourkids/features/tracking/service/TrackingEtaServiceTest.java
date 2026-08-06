package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.RouteEtaDto;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.event.TrackingAlertRaisedEvent;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link TrackingEtaService} — tính lại ETA tới checkpoint kế tiếp, đánh dấu trễ và
 * mở/đóng cảnh báo ETA_DELAY, hạ cấp trạng thái khi provider định tuyến lỗi.
 */
@ExtendWith(MockitoExtension.class)
class TrackingEtaServiceTest {

    @Mock private RouteEtaService routeEtaService;
    @Mock private OperationCheckpointRepository checkpointRepository;
    @Mock private TrackerAssignmentRepository assignmentRepository;
    @Mock private VehicleJourneyRepository journeyRepository;
    @Mock private TrackingAlertRepository trackingAlertRepository;
    @Mock private TrackingSseService trackingSseService;
    @Mock private GeoMath geoMath;
    @Mock private ApplicationEventPublisher eventPublisher;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private TrackingEtaService service;

    private final UUID planId = UUID.randomUUID();
    private final UUID assignmentId = UUID.randomUUID();
    private final UUID checkpointId = UUID.randomUUID();
    private final UUID deviceId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new TrackingEtaService(
                routeEtaService, checkpointRepository, assignmentRepository, journeyRepository,
                trackingAlertRepository, trackingSseService, geoMath, objectMapper, eventPublisher);
    }

    private TrackerAssignment assignment() {
        return TrackerAssignment.builder()
                .id(assignmentId)
                .operationPlanId(planId)
                .build();
    }

    private OperationCheckpoint checkpoint(Instant plannedStart) {
        OperationCheckpoint checkpoint = mock(OperationCheckpoint.class);
        when(checkpoint.getId()).thenReturn(checkpointId);
        when(checkpoint.getLatitude()).thenReturn(21.0409);
        when(checkpoint.getLongitude()).thenReturn(105.7988);
        // Not every branch reads plannedStart/name (degraded + not-delayed paths skip them).
        lenient().when(checkpoint.getPlannedStart()).thenReturn(plannedStart);
        lenient().when(checkpoint.getName()).thenReturn("Bảo tàng");
        return checkpoint;
    }

    @Test
    void refreshEtaIgnoresNullInputs() {
        service.refreshEta(null, BigDecimal.ONE, BigDecimal.ONE, deviceId);

        verifyNoInteractions(routeEtaService, assignmentRepository, trackingSseService);
    }

    @Test
    void refreshEtaSkipsWhenNoNextCheckpoint() {
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId)).thenReturn(List.of());

        service.refreshEta(assignment(), new BigDecimal("21.00"), new BigDecimal("105.80"), deviceId);

        verify(routeEtaService, never()).routeEta(any(), any(), any(), any());
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    void refreshEtaReadyWithinThresholdPersistsAndPublishes() {
        OperationCheckpoint checkpoint = checkpoint(Instant.now().plus(1, ChronoUnit.DAYS));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId))
                .thenReturn(List.of(checkpoint));
        when(routeEtaService.routeEta(any(), any(), any(), any()))
                .thenReturn(new RouteEtaDto(1500, 600, "ok", false));
        when(trackingAlertRepository.findByOperationPlanIdAndDedupeKeyAndStatus(eq(planId), any(), eq("OPEN")))
                .thenReturn(Optional.empty());

        TrackerAssignment assignment = assignment();
        service.refreshEta(assignment, new BigDecimal("21.00"), new BigDecimal("105.80"), deviceId);

        assertThat(assignment.getEtaByCheckpoint()).contains("\"providerStatus\":\"READY\"");
        assertThat(assignment.getEtaByCheckpoint()).contains("\"delayed\":false");
        verify(assignmentRepository).save(assignment);
        verify(trackingSseService).publishEvent(eq(planId), eq("eta.updated"), any());
        verify(trackingAlertRepository, never()).save(any());
    }

    @Test
    void refreshEtaDelayedOpensAlertAndRaisesEvent() {
        OperationCheckpoint checkpoint = checkpoint(Instant.now().minus(2, ChronoUnit.HOURS));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId))
                .thenReturn(List.of(checkpoint));
        when(routeEtaService.routeEta(any(), any(), any(), any()))
                .thenReturn(new RouteEtaDto(1500, 600, "ok", false));
        when(trackingAlertRepository.findByOperationPlanIdAndDedupeKeyAndStatus(eq(planId), any(), eq("OPEN")))
                .thenReturn(Optional.empty());

        TrackerAssignment assignment = assignment();
        service.refreshEta(assignment, new BigDecimal("21.00"), new BigDecimal("105.80"), deviceId);

        assertThat(assignment.getEtaByCheckpoint()).contains("\"delayed\":true");
        verify(trackingAlertRepository).save(any());
        verify(eventPublisher).publishEvent(any(TrackingAlertRaisedEvent.class));
        verify(assignmentRepository).save(assignment);
    }

    @Test
    void refreshEtaDegradedRouteMarksUnavailable() {
        OperationCheckpoint checkpoint = checkpoint(Instant.now().plus(1, ChronoUnit.DAYS));
        when(checkpointRepository.findByOperationPlanIdOrderBySortOrderAsc(planId))
                .thenReturn(List.of(checkpoint));
        when(routeEtaService.routeEta(any(), any(), any(), any()))
                .thenReturn(new RouteEtaDto(null, null, null, true));

        TrackerAssignment assignment = assignment();
        service.refreshEta(assignment, new BigDecimal("21.00"), new BigDecimal("105.80"), deviceId);

        assertThat(assignment.getEtaByCheckpoint()).contains("\"providerStatus\":\"UNAVAILABLE\"");
        verify(assignmentRepository).save(assignment);
        verify(trackingSseService).publishEvent(eq(planId), eq("eta.updated"), any());
        verifyNoInteractions(eventPublisher);
    }
}
