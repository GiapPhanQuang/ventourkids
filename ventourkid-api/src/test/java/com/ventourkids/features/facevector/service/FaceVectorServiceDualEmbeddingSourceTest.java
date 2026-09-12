package com.ventourkids.features.facevector.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.authorization.service.ConsentGateService;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
import com.ventourkids.features.facevector.repository.FaceVectorJdbcRepository;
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

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * KTBMS-FACE-IMP-007 (dual-vector embedding): {@code enroll()}/{@code insertEmbedding()} now tag
 * every row with {@code embedding_source} (derived from the declared model version) and scope the
 * "revoke previous primary" call to the SAME source — saving a mobile-ONNX vector must not
 * retire an existing server-InsightFace vector for the same student, and vice versa. Since all
 * raw SQL has moved to {@link FaceVectorJdbcRepository}, the assertions now target the repository
 * method calls rather than raw {@code JdbcTemplate.update} SQL strings.
 */
@ExtendWith(MockitoExtension.class)
class FaceVectorServiceDualEmbeddingSourceTest {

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
    private UUID studentId;

    @BeforeEach
    void setUp() {
        service = new FaceVectorService(
                documentMetadataRepository, insightFaceClient, faceVectorJdbcRepository, objectMapper, s3Client,
                "test-bucket", kafkaEventPublisher, "InsightFace", "buffalo_l", 512,
                consentGateService, rosterStudentNameResolver, auditLogRepository, 7, 30);

        studentId = UUID.randomUUID();
        // operationPlanId == null short-circuits assertFaceAttendanceAuthorized's consent gate
        // (no active trip yet) — irrelevant to this test's focus on embedding_source tagging.
        when(faceVectorJdbcRepository.findRosterStudent(any(), any()))
                .thenReturn(Optional.of(new FaceVectorJdbcRepository.RosterFaceRow(
                        studentId,
                        UUID.randomUUID(),
                        null,
                        null,
                        null)));
    }

    @Test
    void enroll_withMobileOnnxModelVersion_taggedMobileSource_revokeScopedToMobileOnly() {
        FaceEnrollmentRequest request = enrollmentRequest("InsightFace", "buffalo_l-mobile-onnx-v1");

        service.enroll(UUID.randomUUID(), request);

        assertEmbeddingSourceUsed("MOBILE_ONNX");
    }

    @Test
    void enroll_withServerModelVersion_taggedServerSource_revokeScopedToServerOnly() {
        FaceEnrollmentRequest request = enrollmentRequest("InsightFace", "buffalo_l");

        service.enroll(UUID.randomUUID(), request);

        assertEmbeddingSourceUsed("SERVER_INSIGHTFACE");
    }

    /** Asserts both the revoke call and the insert call are scoped/tagged with the given source. */
    private void assertEmbeddingSourceUsed(String expectedSource) {
        verify(faceVectorJdbcRepository).revokeActivePrimaryEmbedding(eq(studentId), eq(expectedSource));

        ArgumentCaptor<FaceVectorJdbcRepository.FaceEmbeddingInsertParams> paramsCaptor =
                ArgumentCaptor.forClass(FaceVectorJdbcRepository.FaceEmbeddingInsertParams.class);
        verify(faceVectorJdbcRepository).insertFaceEmbedding(paramsCaptor.capture());
        assertThat(paramsCaptor.getValue().embeddingSource()).isEqualTo(expectedSource);
        assertThat(paramsCaptor.getValue().rosterStudentId()).isEqualTo(studentId);
        assertThat(paramsCaptor.getValue().primary()).isTrue();
    }

    private FaceEnrollmentRequest enrollmentRequest(String modelName, String modelVersion) {
        List<Double> embedding = new ArrayList<>(Collections.nCopies(512, 0.1));
        return new FaceEnrollmentRequest(
                studentId,
                null,
                null,
                "mobile://face/capture.jpg",
                null,
                null,
                null,
                "CENTER",
                null,
                null,
                null,
                true,
                Instant.now(),
                null,
                modelName,
                modelVersion,
                embedding,
                true);
    }
}
