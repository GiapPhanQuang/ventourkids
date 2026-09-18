package com.ventourkids.features.retention.service;

import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.features.identity.service.AuditEventService;
import com.ventourkids.features.retention.repository.RetentionJdbcRepository;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FaceRetentionServiceTest {

    private final BookingRosterStudentRepository rosterStudentRepository = mock(BookingRosterStudentRepository.class);
    private final DocumentMetadataRepository documentMetadataRepository = mock(DocumentMetadataRepository.class);
    private final RetentionLegalHoldService legalHoldService = mock(RetentionLegalHoldService.class);
    private final AuditEventService auditEventService = mock(AuditEventService.class);
    private final KafkaEventPublisher kafkaEventPublisher = mock(KafkaEventPublisher.class);
    private final RetentionJdbcRepository retentionRepository = mock(RetentionJdbcRepository.class);
    private final S3Client s3Client = mock(S3Client.class);

    private FaceRetentionService service;

    @BeforeEach
    void setUp() {
        service = new FaceRetentionService(
                rosterStudentRepository,
                documentMetadataRepository,
                legalHoldService,
                auditEventService,
                kafkaEventPublisher,
                retentionRepository,
                s3Client,
                "ventourkids-local");
    }

    @Test
    void purgeByOperationPlan_skipsWhenLegalHold() {
        UUID planId = UUID.randomUUID();
        when(legalHoldService.hasOpenIncident(planId)).thenReturn(true);

        int purged = service.purgeByOperationPlan(planId);

        assertThat(purged).isZero();
        verify(rosterStudentRepository, never()).findByOperationPlan_Id(any());
    }

    @Test
    void purgeByOperationPlan_isIdempotentWhenNoFaceDataLeft() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(legalHoldService.hasOpenIncident(planId)).thenReturn(false);

        BookingRosterStudent student = mock(BookingRosterStudent.class);
        when(student.getId()).thenReturn(studentId);
        when(rosterStudentRepository.findByOperationPlan_Id(planId)).thenReturn(List.of(student));
        when(retentionRepository.findCaptureDocumentIds(studentId)).thenReturn(List.of());
        when(retentionRepository.findProfileImageDocumentMetadataId(studentId)).thenReturn(null);
        when(retentionRepository.deleteEmbeddings(studentId)).thenReturn(0);

        int purged = service.purgeByOperationPlan(planId);

        assertThat(purged).isZero();
        verify(kafkaEventPublisher, never()).publishElasticsearchSyncEvent(any(), any());
        verify(auditEventService, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void purgeByOperationPlan_deletesEmbeddings() {
        UUID planId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(legalHoldService.hasOpenIncident(planId)).thenReturn(false);

        BookingRosterStudent student = mock(BookingRosterStudent.class);
        when(student.getId()).thenReturn(studentId);
        when(rosterStudentRepository.findByOperationPlan_Id(planId)).thenReturn(List.of(student));
        when(retentionRepository.findCaptureDocumentIds(studentId)).thenReturn(List.of());
        when(retentionRepository.findProfileImageDocumentMetadataId(studentId)).thenReturn(null);
        when(retentionRepository.deleteEmbeddings(studentId)).thenReturn(2);

        int purged = service.purgeByOperationPlan(planId);

        assertThat(purged).isEqualTo(1);
        verify(kafkaEventPublisher).publishElasticsearchSyncEvent(eq("CONSENT_FACE_REVOKED"), any());
    }
}
