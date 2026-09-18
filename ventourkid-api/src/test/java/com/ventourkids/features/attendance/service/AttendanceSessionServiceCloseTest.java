package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.CloseAttendanceSessionResponse;
import com.ventourkids.features.attendance.repository.AttendanceSessionJdbcRepository;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.parent.service.TripFieldGrantService;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import com.ventourkids.features.tracking.service.CheckpointProgressService;
import com.ventourkids.features.tracking.service.TrackingIncidentService;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.service.OperationPlanExecutionService;
import com.ventourkids.management.operationplan.service.OperationPlanStateMachine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * closeSession() used to auto-mark every still-PENDING student ABSENT and close anyway. Reported
 * 2026-08-26: the guide wants closing refused instead — every student must be explicitly accounted
 * for (present or overridden absent with a reason) before the session can close at all.
 */
@ExtendWith(MockitoExtension.class)
class AttendanceSessionServiceCloseTest {

    @Mock private AttendanceSessionJdbcRepository sessionRepository;
    @Mock private ObjectMapper objectMapper;
    @Mock private KafkaEventPublisher kafkaEventPublisher;
    @Mock private OperationPlanRepository operationPlanRepository;
    @Mock private OperationPlanStateMachine operationPlanStateMachine;
    @Mock private TripFieldGrantService tripFieldGrantService;
    @Mock private OperationPlanExecutionService operationPlanExecutionService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private CheckpointProgressService checkpointProgressService;
    @Mock private TrackingIncidentService trackingIncidentService;
    @Mock private SchoolTourAccessService schoolTourAccessService;
    @Mock private RosterStudentNameResolver rosterStudentNameResolver;
    @Mock private AuditLogRepository auditLogRepository;

    private AttendanceSessionService service;

    @BeforeEach
    void setUp() {
        service = new AttendanceSessionService(
                sessionRepository, objectMapper, kafkaEventPublisher, operationPlanRepository,
                operationPlanStateMachine, tripFieldGrantService, operationPlanExecutionService,
                eventPublisher, checkpointProgressService, trackingIncidentService,
                schoolTourAccessService, rosterStudentNameResolver,
                auditLogRepository, 7, 30);
        lenient().when(schoolTourAccessService.isSchoolRepresentative(any())).thenReturn(false);
    }

    @Test
    void closeSession_refusesWhenStudentsStillPending() {
        UUID sessionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        when(sessionRepository.findSessionStatus(sessionId)).thenReturn("OPEN");
        when(sessionRepository.queryStatusCounts(sessionId)).thenReturn(List.of(
                Map.of("final_status", "PRESENT", "count", 3L, "overridden", 0L),
                Map.of("final_status", "PENDING", "count", 2L, "overridden", 0L)));

        assertThatThrownBy(() -> service.closeSession(actorId, sessionId))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getCode()).isEqualTo("ATT-010"));

        verify(sessionRepository, never()).closeSessionRow(any(), any(), any(), any());
        verify(kafkaEventPublisher, never()).publishAttendanceEvent(any(), any());
    }

    @Test
    void closeSession_succeedsWhenNoStudentsPending() {
        UUID sessionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        when(sessionRepository.findSessionStatus(sessionId)).thenReturn("OPEN");
        when(sessionRepository.queryStatusCounts(sessionId)).thenReturn(List.of(
                Map.of("final_status", "PRESENT", "count", 4L, "overridden", 0L),
                Map.of("final_status", "ABSENT", "count", 1L, "overridden", 1L)));
        when(sessionRepository.findSessionOperationCheckpointId(sessionId)).thenReturn(checkpointId);

        CloseAttendanceSessionResponse response = service.closeSession(actorId, sessionId);

        assertThat(response.status()).isEqualTo("CLOSED");
        verify(sessionRepository).closeSessionRow(any(UUID.class), any(UUID.class), any(Timestamp.class), any());
    }
}
