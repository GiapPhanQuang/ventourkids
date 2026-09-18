package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.attendance.repository.AttendanceSessionJdbcRepository;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.service.OperationPlanExecutionService;
import com.ventourkids.management.operationplan.service.OperationPlanStateMachine;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.parent.service.TripFieldGrantService;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import com.ventourkids.features.tracking.service.CheckpointProgressService;
import com.ventourkids.features.tracking.service.TrackingIncidentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

/**
 * Phase 0 (raw-SQL-to-repository migration): {@code writeAudit} used to hand-roll
 * {@code INSERT INTO audit_logs} via JdbcTemplate; now it goes through the already-existing
 * {@link AuditLogRepository}/{@link AuditLog} (same pattern as {@code RosterAuditService}).
 * This test only covers that one method — the rest of the raw SQL in this class is unrelated
 * and untouched (see Phase 1+ of the migration plan).
 *
 * <p>Post Phase 1 migration: the raw JDBC surface moved into {@link AttendanceSessionJdbcRepository},
 * so this test mocks that repository instead of the underlying {@code JdbcTemplate}.
 */
@ExtendWith(MockitoExtension.class)
class AttendanceSessionServiceAuditTest {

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
    }

    @Test
    void writeAudit_savesThroughAuditLogRepository_notRawSql() {
        UUID sessionId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        UUID rosterStudentId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        service.writeAudit(sessionId, checkpointId, rosterStudentId, actorId,
                "SESSION_STARTED", null, java.util.Map.of("studentCount", 12));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();

        assertThat(saved.getDomain()).isEqualTo("ATTENDANCE");
        assertThat(saved.getAction()).isEqualTo("SESSION_STARTED");
        assertThat(saved.getActorAccountId()).isEqualTo(actorId);
        assertThat(saved.getTargetId()).isEqualTo(sessionId);
        assertThat(saved.getTargetType()).isEqualTo("ATTENDANCE_SESSION");
        assertThat(saved.getPayload())
                .containsEntry("sessionId", sessionId)
                .containsEntry("checkpointId", checkpointId)
                .containsEntry("rosterStudentId", rosterStudentId)
                .containsEntry("detail", java.util.Map.of("studentCount", 12));
        // The JDBC surface now lives on AttendanceSessionJdbcRepository — writeAudit must never touch it.
        org.mockito.Mockito.verifyNoInteractions(sessionRepository);
    }

    @Test
    void writeAudit_withReason_setsReasonOnAuditLog() {
        UUID sessionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        service.writeAudit(sessionId, null, null, actorId, "RECORD_OVERRIDDEN", "wrong scan", null);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getReason()).isEqualTo("wrong scan");
        // Optional fields omitted from the body map when null (matches old JSON shape).
        assertThat(captor.getValue().getPayload()).containsOnlyKeys("sessionId");
    }
}
