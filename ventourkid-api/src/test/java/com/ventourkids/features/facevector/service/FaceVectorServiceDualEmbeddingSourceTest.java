package com.ventourkids.features.facevector.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.authorization.service.ConsentGateService;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import software.amazon.awssdk.services.s3.S3Client;

import java.sql.ResultSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * KTBMS-FACE-IMP-007 (dual-vector embedding): {@code enroll()}/{@code insertEmbedding()} now tag
 * every row with {@code embedding_source} (derived from the declared model version) and scope the
 * "revoke previous primary" UPDATE to the SAME source — saving a mobile-ONNX vector must not
 * retire an existing server-InsightFace vector for the same student, and vice versa.
 */
@ExtendWith(MockitoExtension.class)
class FaceVectorServiceDualEmbeddingSourceTest {

    @Mock private DocumentMetadataRepository documentMetadataRepository;
    @Mock private InsightFaceClient insightFaceClient;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private ObjectMapper objectMapper;
    @Mock private S3Client s3Client;
    @Mock private KafkaEventPublisher kafkaEventPublisher;
    @Mock private ConsentGateService consentGateService;
    @Mock private RosterStudentNameResolver rosterStudentNameResolver;
    @Mock private AuditLogRepository auditLogRepository;

    private FaceVectorService service;
    private UUID studentId;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        service = new FaceVectorService(
                documentMetadataRepository, insightFaceClient, jdbcTemplate, objectMapper, s3Client,
                "test-bucket", kafkaEventPublisher, "InsightFace", "buffalo_l", 512,
                consentGateService, rosterStudentNameResolver, auditLogRepository, 7);

        studentId = UUID.randomUUID();
        // resolveRosterStudent(): stub the roster lookup query generically by invoking the real
        // RowMapper against a mocked ResultSet — the row's RosterFaceRow type is private to
        // FaceVectorService, so it can only be constructed from inside its own RowMapper lambda.
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(invocation -> {
                    RowMapper<Object> mapper = invocation.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getObject("id", UUID.class)).thenReturn(studentId);
                    when(rs.getObject("school_id", UUID.class)).thenReturn(UUID.randomUUID());
                    // operationPlanId == null short-circuits assertFaceAttendanceAuthorized's
                    // consent gate (no active trip yet) — irrelevant to this test's focus.
                    when(rs.getObject("operation_plan_id", UUID.class)).thenReturn(null);
                    when(rs.getString("profile_image_url")).thenReturn(null);
                    when(rs.getTimestamp("profile_image_uploaded_at")).thenReturn(null);
                    return List.of(mapper.mapRow(rs, 0));
                });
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

    /** Asserts both the revoke UPDATE and the INSERT are scoped/tagged with the given source. */
    @SuppressWarnings("unchecked")
    private void assertEmbeddingSourceUsed(String expectedSource) {
        // Only 2 calls expected here: the revoke UPDATE + the INSERT from insertEmbedding().
        // updateRosterProfileImage() no-ops in this test because hasColumn() (unstubbed
        // queryForObject) defaults to false — profile-image sync isn't this test's concern.
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate, times(2)).update(sqlCaptor.capture(), paramsCaptor.capture());

        List<String> sqls = sqlCaptor.getAllValues();
        List<Object[]> paramsList = paramsCaptor.getAllValues();

        int revokeIndex = indexOfSqlContaining(sqls, "SET is_primary = false");
        assertThat(revokeIndex).as("revoke-primary UPDATE was executed").isGreaterThanOrEqualTo(0);
        assertThat(sqls.get(revokeIndex)).contains("embedding_source = ?");
        assertThat(paramsList.get(revokeIndex)).contains(expectedSource);

        int insertIndex = indexOfSqlContaining(sqls, "INSERT INTO face_embedding");
        assertThat(insertIndex).as("INSERT into face_embedding was executed").isGreaterThanOrEqualTo(0);
        assertThat(sqls.get(insertIndex)).contains("embedding_source");
        assertThat(paramsList.get(insertIndex)).contains(expectedSource);
    }

    private int indexOfSqlContaining(List<String> sqls, String needle) {
        for (int i = 0; i < sqls.size(); i++) {
            if (sqls.get(i).contains(needle)) {
                return i;
            }
        }
        return -1;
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
