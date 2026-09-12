package com.ventourkids.features.facevector.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.authorization.service.ConsentGateService;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureRequest;
import com.ventourkids.features.facevector.repository.FaceVectorJdbcRepository;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.features.media.service.InsightFaceClient;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.s3.S3Client;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

/**
 * Phase 0 (raw-SQL-to-repository migration): {@code insertAttendanceMatchLog} used to hand-roll
 * {@code INSERT INTO audit_logs} via JdbcTemplate; now it goes through the already-existing
 * {@link AuditLogRepository}/{@link AuditLog}. All other raw SQL has since moved to
 * {@link FaceVectorJdbcRepository}, so the test only needs to prove the audit-write path is
 * still repository-mediated and does not fall back to any raw DB access.
 */
@ExtendWith(MockitoExtension.class)
class FaceVectorServiceAuditTest {

    @Mock private DocumentMetadataRepository documentMetadataRepository;
    @Mock private InsightFaceClient insightFaceClient;
    @Mock private FaceVectorJdbcRepository faceVectorJdbcRepository;
    @Mock private ObjectMapper objectMapper;
    @Mock private S3Client s3Client;
    @Mock private KafkaEventPublisher kafkaEventPublisher;
    @Mock private ConsentGateService consentGateService;
    @Mock private RosterStudentNameResolver rosterStudentNameResolver;
    @Mock private AuditLogRepository auditLogRepository;

    private FaceVectorService service;

    @BeforeEach
    void setUp() {
        service = new FaceVectorService(
                documentMetadataRepository, insightFaceClient, faceVectorJdbcRepository, objectMapper, s3Client,
                "test-bucket", kafkaEventPublisher, "InsightFace", "buffalo_l", 512,
                consentGateService, rosterStudentNameResolver, auditLogRepository, 7, 30);
    }

    @Test
    void insertAttendanceMatchLog_savesThroughAuditLogRepository_notRawSql() {
        UUID tourId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID detectedStudentId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        FaceAttendanceCaptureRequest request = new FaceAttendanceCaptureRequest(
                tourId, schoolId, null, checkpointId, sessionId, "camera://frame.jpg",
                "InsightFace", "buffalo_l", null, null, null);

        UUID logId = service.insertAttendanceMatchLog(
                request, sessionId, schoolId, detectedStudentId, detectedStudentId,
                new BigDecimal("0.91"), "MATCHED", actorId, 123);

        assertThat(logId).isNotNull();
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();

        assertThat(saved.getId()).isEqualTo(logId);
        assertThat(saved.getDomain()).isEqualTo("FACE_MATCH");
        assertThat(saved.getAction()).isEqualTo("ATTENDANCE_CAPTURE");
        assertThat(saved.getActorAccountId()).isEqualTo(actorId);
        assertThat(saved.getTargetId()).isEqualTo(detectedStudentId);
        assertThat(saved.getTargetType()).isEqualTo("ROSTER_STUDENT");
        assertThat(saved.getToStatus()).isEqualTo("MATCHED");
        assertThat(saved.getPayload())
                .containsEntry("result", "MATCHED")
                .containsEntry("processingTimeMs", 123);
        // Audit-log write must not accidentally reach for raw JDBC now that all other SQL
        // lives in FaceVectorJdbcRepository — nothing on that repo should be touched either.
        org.mockito.Mockito.verifyNoInteractions(faceVectorJdbcRepository);
    }

    @Test
    void insertAttendanceMatchLog_fallsBackToMatchedStudentId_whenNotDetected() {
        UUID tourId = UUID.randomUUID();
        UUID matchedStudentId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        FaceAttendanceCaptureRequest request = new FaceAttendanceCaptureRequest(
                tourId, null, null, null, null, null, null, null, null, null, null);

        service.insertAttendanceMatchLog(
                request, null, null, null, matchedStudentId, null, "LOW_CONFIDENCE", actorId, 40);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getTargetId()).isEqualTo(matchedStudentId);
    }
}
