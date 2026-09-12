package com.ventourkids.features.attendance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.attendance.dto.OfflineSyncRequest;
import com.ventourkids.features.attendance.dto.OfflineSyncResponse;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * syncOffline() used to validate-then-write each ATTENDANCE_MARK item with its own full round-trip
 * chain (session-match, session-status, roster-membership, conflict-check, write, re-fetch) — slow
 * against the remote Supabase DB (~520ms/record measured, 36 records = 34s, past mobile's 15s
 * timeout) once a backlog built up. 2026-08-29: rewritten to validate every item using per-session
 * caches (not per-record queries) and batch-write everything that passed validation in one SQL
 * round trip, WITHOUT touching the per-record conflict-detection semantics that made a naive
 * single-batch (validate+write together) unsafe. These tests exist because, before this change,
 * NOTHING exercised syncOffline()'s actual logic — OfflineSyncControllerTest only mocks the whole
 * service at the controller boundary.
 */
@ExtendWith(MockitoExtension.class)
class AttendanceSessionServiceOfflineSyncTest {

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

    private OfflineSyncRequest.RecordItem markItem(
            UUID sessionId, UUID planItemId, UUID rosterStudentId, String finalStatus) {
        return new OfflineSyncRequest.RecordItem(
                sessionId, planItemId, rosterStudentId, finalStatus,
                Instant.parse("2026-08-29T10:00:00Z"), "Offline scan", UUID.randomUUID(), null, null);
    }

    @Test
    void syncOffline_writesValidRecordAndReportsSynced() {
        UUID actorId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID planItemId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();

        when(sessionRepository.countSessionMatchingPlanItem(sessionId, planItemId)).thenReturn(1);
        when(sessionRepository.findSessionStatus(sessionId)).thenReturn("OPEN");
        when(sessionRepository.findSessionOperationCheckpointId(sessionId)).thenReturn(checkpointId);
        when(sessionRepository.filterRosterStudentsInSession(eq(sessionId), any()))
                .thenReturn(Set.of(studentId));

        OfflineSyncResponse response = service.syncOffline(actorId,
                new OfflineSyncRequest(List.of(markItem(sessionId, planItemId, studentId, "PRESENT"))));

        assertThat(response.synced()).isEqualTo(1);
        assertThat(response.conflicts()).isEqualTo(0);
        assertThat(response.records()).hasSize(1);
        assertThat(response.records().get(0).result()).isEqualTo("SYNCED");

        ArgumentCaptor<List<AttendanceSessionJdbcRepository.OverrideBatchRow>> batchCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(sessionRepository).batchUpsertAttendanceRecordOverride(batchCaptor.capture());
        assertThat(batchCaptor.getValue()).hasSize(1);
        assertThat(batchCaptor.getValue().get(0).rosterStudentId()).isEqualTo(studentId);
        assertThat(batchCaptor.getValue().get(0).finalStatus()).isEqualTo("PRESENT");
        verify(kafkaEventPublisher).publishAttendanceEvent(eq("RECORD_OVERRIDDEN"), any());
        // Never queried — no baseVersion/serverUpdatedAt on this item, so the conflict-diff read is skipped.
        verify(sessionRepository, never()).findCurrentAttendanceRecord(any(), any(), any());
    }

    @Test
    void syncOffline_closedSessionReportsConflictAndNeverWrites() {
        UUID actorId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID planItemId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();

        when(sessionRepository.countSessionMatchingPlanItem(sessionId, planItemId)).thenReturn(1);
        when(sessionRepository.findSessionStatus(sessionId)).thenReturn("CLOSED");
        when(sessionRepository.findSessionOperationCheckpointId(sessionId)).thenReturn(checkpointId);

        OfflineSyncResponse response = service.syncOffline(actorId,
                new OfflineSyncRequest(List.of(markItem(sessionId, planItemId, studentId, "PRESENT"))));

        assertThat(response.synced()).isEqualTo(0);
        assertThat(response.conflicts()).isEqualTo(1);
        assertThat(response.records().get(0).result()).isEqualTo("CONFLICT");
        assertThat(response.records().get(0).conflictCode()).isEqualTo("CONFLICT_SESSION_CLOSED");
        verify(sessionRepository, never()).batchUpsertAttendanceRecordOverride(any());
        verify(kafkaEventPublisher, never()).publishAttendanceEvent(any(), any());
        verify(auditLogRepository).save(any());
    }

    @Test
    void syncOffline_staleClientBaseVersionReportsRecordModifiedConflict() {
        UUID actorId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID planItemId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();

        OfflineSyncRequest.RecordItem item = new OfflineSyncRequest.RecordItem(
                sessionId, planItemId, studentId, "PRESENT",
                Instant.parse("2026-08-29T10:00:00Z"), "Offline scan", UUID.randomUUID(),
                null, Instant.parse("2026-08-29T09:00:00Z"));

        when(sessionRepository.countSessionMatchingPlanItem(sessionId, planItemId)).thenReturn(1);
        when(sessionRepository.findSessionStatus(sessionId)).thenReturn("OPEN");
        when(sessionRepository.findSessionOperationCheckpointId(sessionId)).thenReturn(checkpointId);
        when(sessionRepository.filterRosterStudentsInSession(eq(sessionId), any()))
                .thenReturn(Set.of(studentId));
        when(sessionRepository.findCurrentAttendanceRecord(sessionId, studentId, checkpointId))
                .thenReturn(new AttendanceSessionJdbcRepository.AttendanceRecordSnapshot(
                        sessionId, checkpointId, studentId, "ABSENT", "MANUAL_OVERRIDE", "Ốm",
                        Instant.parse("2026-08-29T09:30:00Z")));

        OfflineSyncResponse response = service.syncOffline(actorId,
                new OfflineSyncRequest(List.of(item)));

        assertThat(response.conflicts()).isEqualTo(1);
        assertThat(response.records().get(0).result()).isEqualTo("CONFLICT");
        assertThat(response.records().get(0).conflictCode()).isEqualTo("CONFLICT_RECORD_MODIFIED");
        verify(sessionRepository, never()).batchUpsertAttendanceRecordOverride(any());
    }

    @Test
    void syncOffline_studentNotInSessionThrows() {
        UUID actorId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID planItemId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();

        when(sessionRepository.countSessionMatchingPlanItem(sessionId, planItemId)).thenReturn(1);
        when(sessionRepository.findSessionStatus(sessionId)).thenReturn("OPEN");
        when(sessionRepository.findSessionOperationCheckpointId(sessionId)).thenReturn(checkpointId);
        when(sessionRepository.filterRosterStudentsInSession(eq(sessionId), any())).thenReturn(Set.of());

        OfflineSyncRequest request = new OfflineSyncRequest(
                List.of(markItem(sessionId, planItemId, studentId, "PRESENT")));

        org.junit.jupiter.api.Assertions.assertThrows(AppException.class,
                () -> service.syncOffline(actorId, request));
        verify(sessionRepository, never()).batchUpsertAttendanceRecordOverride(any());
    }

    @Test
    void syncOffline_multipleRecordsSameSessionOnlyQuerySessionFactsOnce() {
        UUID actorId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID planItemId = UUID.randomUUID();
        UUID studentA = UUID.randomUUID();
        UUID studentB = UUID.randomUUID();
        UUID studentC = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();

        when(sessionRepository.countSessionMatchingPlanItem(sessionId, planItemId)).thenReturn(1);
        when(sessionRepository.findSessionStatus(sessionId)).thenReturn("OPEN");
        when(sessionRepository.findSessionOperationCheckpointId(sessionId)).thenReturn(checkpointId);
        when(sessionRepository.filterRosterStudentsInSession(eq(sessionId), any()))
                .thenReturn(Set.of(studentA, studentB, studentC));

        OfflineSyncResponse response = service.syncOffline(actorId, new OfflineSyncRequest(List.of(
                markItem(sessionId, planItemId, studentA, "PRESENT"),
                markItem(sessionId, planItemId, studentB, "ABSENT"),
                markItem(sessionId, planItemId, studentC, "PRESENT"))));

        assertThat(response.synced()).isEqualTo(3);
        // The whole point of the per-session cache: 3 records sharing one session must only cost
        // ONE findSessionStatus/findSessionOperationCheckpointId/filterRosterStudentsInSession call
        // between them, not three.
        verify(sessionRepository, times(1)).findSessionStatus(sessionId);
        verify(sessionRepository, times(1)).findSessionOperationCheckpointId(sessionId);
        verify(sessionRepository, times(1)).filterRosterStudentsInSession(eq(sessionId), any());
        // ...but still one batched write call carrying all 3 rows.
        ArgumentCaptor<List<AttendanceSessionJdbcRepository.OverrideBatchRow>> batchCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(sessionRepository).batchUpsertAttendanceRecordOverride(batchCaptor.capture());
        assertThat(batchCaptor.getValue()).hasSize(3);
    }

    @Test
    void syncOffline_attendanceMarkCommandFoldsIntoCommandResults() {
        UUID actorId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID planItemId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        UUID clientMutationId = UUID.randomUUID();

        when(sessionRepository.countSessionMatchingPlanItem(sessionId, planItemId)).thenReturn(1);
        when(sessionRepository.findSessionStatus(sessionId)).thenReturn("OPEN");
        when(sessionRepository.findSessionOperationCheckpointId(sessionId)).thenReturn(checkpointId);
        when(sessionRepository.filterRosterStudentsInSession(eq(sessionId), any()))
                .thenReturn(Set.of(studentId));
        when(objectMapper.convertValue(any(), eq(OfflineSyncRequest.RecordItem.class)))
                .thenReturn(markItem(sessionId, planItemId, studentId, "PRESENT"));

        OfflineSyncRequest.CommandItem command = new OfflineSyncRequest.CommandItem(
                clientMutationId, "ATTENDANCE_MARK", Instant.now(), null, null,
                java.util.Map.of("attendanceSessionId", sessionId.toString()));

        OfflineSyncResponse response = service.syncOffline(actorId,
                new OfflineSyncRequest(null, List.of(command)));

        assertThat(response.synced()).isEqualTo(1);
        assertThat(response.commands()).hasSize(1);
        assertThat(response.commands().get(0).result()).isEqualTo("SYNCED");
        assertThat(response.commands().get(0).clientMutationId()).isEqualTo(clientMutationId);
    }
}
