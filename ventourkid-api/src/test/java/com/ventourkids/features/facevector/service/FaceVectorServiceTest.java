package com.ventourkids.features.facevector.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.service.ConsentGateService;
import com.ventourkids.features.facevector.dto.FaceSearchRequest;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.features.media.service.InsightFaceClient;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Unit test cho {@link FaceVectorService#search} — cổng validate embedding trước khi truy vấn:
 * bắt buộc có dữ liệu, đúng số chiều model (512) và không chứa giá trị bất thường (NaN/Inf).
 */
@ExtendWith(MockitoExtension.class)
class FaceVectorServiceTest {

    private static final int DIM = 512;

    @Mock private DocumentMetadataRepository documentMetadataRepository;
    @Mock private InsightFaceClient insightFaceClient;
    @Mock private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Mock private S3Client s3Client;
    @Mock private KafkaEventPublisher kafkaEventPublisher;
    @Mock private ConsentGateService consentGateService;
    @Mock private RosterStudentNameResolver rosterStudentNameResolver;

    private FaceVectorService service;

    @BeforeEach
    void setUp() {
        service = new FaceVectorService(
                documentMetadataRepository, insightFaceClient, jdbcTemplate, new ObjectMapper(),
                s3Client, "ventourkids-test", kafkaEventPublisher,
                "InsightFace", "buffalo_l", DIM, consentGateService, rosterStudentNameResolver, 7);
    }

    @Test
    void searchRejectsEmptyEmbedding() {
        FaceSearchRequest request = new FaceSearchRequest(UUID.randomUUID(), List.of(), null);

        assertThatThrownBy(() -> service.search(request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Embedding is required");
        // guard rejects before any DB / S3 access
        verifyNoInteractions(jdbcTemplate, s3Client);
    }

    @Test
    void searchRejectsWrongDimension() {
        FaceSearchRequest request =
                new FaceSearchRequest(UUID.randomUUID(), List.of(0.1, 0.2, 0.3), null);

        assertThatThrownBy(() -> service.search(request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Embedding dimension must be " + DIM);
        verifyNoInteractions(jdbcTemplate, s3Client);
    }

    @Test
    void searchRejectsNonFiniteValues() {
        List<Double> embedding = new ArrayList<>(Collections.nCopies(DIM, 0.0123));
        embedding.set(0, Double.NaN);
        FaceSearchRequest request = new FaceSearchRequest(UUID.randomUUID(), embedding, null);

        assertThatThrownBy(() -> service.search(request))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("invalid values");
        verifyNoInteractions(jdbcTemplate, s3Client);
    }
}
