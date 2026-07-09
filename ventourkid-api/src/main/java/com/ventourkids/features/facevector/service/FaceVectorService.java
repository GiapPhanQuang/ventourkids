package com.ventourkids.features.facevector.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureRequest;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureResponse;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
import com.ventourkids.features.facevector.dto.FaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceSearchRequest;
import com.ventourkids.features.facevector.dto.FaceSearchResult;
import com.ventourkids.features.facevector.dto.FaceStatusResponse;
import com.ventourkids.features.facevector.entity.FaceAttendanceMatchLog;
import com.ventourkids.features.facevector.entity.FaceModel;
import com.ventourkids.features.facevector.entity.FaceProfile;
import com.ventourkids.features.facevector.entity.FaceSample;
import com.ventourkids.features.facevector.repository.FaceAttendanceMatchLogRepository;
import com.ventourkids.features.facevector.repository.FaceModelRepository;
import com.ventourkids.features.facevector.repository.FaceProfileRepository;
import com.ventourkids.features.facevector.repository.FaceSampleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class FaceVectorService {
    private static final String DEFAULT_MODEL_NAME = "InsightFace";
    private static final String DEFAULT_MODEL_VERSION = "default";
    private static final BigDecimal DEFAULT_MATCH_THRESHOLD = new BigDecimal("0.72");
    private static final BigDecimal LOW_CONFIDENCE_THRESHOLD = new BigDecimal("0.50");
    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;

    private final FaceProfileRepository faceProfileRepository;
    private final FaceSampleRepository faceSampleRepository;
    private final FaceModelRepository faceModelRepository;
    private final FaceAttendanceMatchLogRepository attendanceMatchLogRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public FaceVectorService(
            FaceProfileRepository faceProfileRepository,
            FaceSampleRepository faceSampleRepository,
            FaceModelRepository faceModelRepository,
            FaceAttendanceMatchLogRepository attendanceMatchLogRepository,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper) {
        this.faceProfileRepository = faceProfileRepository;
        this.faceSampleRepository = faceSampleRepository;
        this.faceModelRepository = faceModelRepository;
        this.attendanceMatchLogRepository = attendanceMatchLogRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public FaceStatusResponse getStatus(UUID studentId) {
        FaceProfile profile = faceProfileRepository.findByStudentId(studentId)
                .orElseThrow(() -> new AppException("FACE-001", "Face profile not found", HttpStatus.NOT_FOUND));
        return toStatusResponse(profile);
    }

    @Transactional
    public FaceEnrollmentResponse enroll(UUID actorId, FaceEnrollmentRequest request) {
        boolean accepted = request.accepted() == null || request.accepted();
        FaceProfile profile = faceProfileRepository.findByStudentId(request.studentId())
                .orElseGet(() -> newProfile(request));
        profile.setSchoolId(request.schoolId());
        profile.setConsentScope("FACE_ATTENDANCE");
        profile.setConsentRecordId(request.consentRecordId());
        profile.setStatus(accepted ? "ENROLLING" : "NOT_ENROLLED");
        profile = faceProfileRepository.save(profile);

        FaceSample sample = new FaceSample();
        sample.setFaceProfileId(profile.getId());
        sample.setImageUrl(request.imageUrl());
        sample.setStorageProvider(StringUtils.hasText(request.storageProvider()) ? request.storageProvider() : "S3");
        sample.setPose(request.pose());
        sample.setQualityScore(request.qualityScore());
        sample.setBlurScore(request.blurScore());
        sample.setBrightnessScore(request.brightnessScore());
        sample.setAccepted(accepted);
        sample.setCapturedBy(actorId);
        sample.setCapturedAt(request.capturedAt());
        sample = faceSampleRepository.save(sample);

        UUID embeddingId = null;
        int embeddingDimension = 0;
        if (accepted && request.embedding() != null && !request.embedding().isEmpty()) {
            List<Double> embedding = validateEmbedding(request.embedding());
            embeddingDimension = embedding.size();
            FaceModel model = resolveModel(request, embeddingDimension);
            embeddingId = insertEmbedding(
                    profile.getId(),
                    sample.getId(),
                    model.getId(),
                    vectorLiteral(embedding),
                    request.qualityScore(),
                    request.primaryEmbedding() == null || request.primaryEmbedding());
            profile.setStatus("ACTIVE");
            faceProfileRepository.save(profile);
        }

        publishOutbox("FACE_ENROLLMENT_SAVED", "FACE_PROFILE", profile.getId(), Map.of(
                "profileId", profile.getId(),
                "sampleId", sample.getId(),
                "studentId", profile.getStudentId(),
                "schoolId", profile.getSchoolId(),
                "accepted", accepted,
                "embeddingStored", embeddingId != null));

        return new FaceEnrollmentResponse(
                profile.getId(),
                sample.getId(),
                embeddingId,
                profile.getStudentId(),
                profile.getSchoolId(),
                profile.getStatus(),
                sample.isAccepted(),
                embeddingDimension);
    }

    @Transactional(readOnly = true)
    public List<FaceSearchResult> search(FaceSearchRequest request) {
        return searchSimilar(request.schoolId(), validateEmbedding(request.embedding()), normalizeTopK(request.topK()));
    }

    @Transactional
    public FaceAttendanceCaptureResponse captureAttendance(UUID actorId, FaceAttendanceCaptureRequest request) {
        Instant startedAt = Instant.now();
        List<FaceSearchResult> candidates = List.of();
        String result = "MANUAL_REQUIRED";
        UUID detectedStudentId = null;
        UUID matchedProfileId = null;
        BigDecimal confidence = null;

        if (request.embedding() != null && !request.embedding().isEmpty()) {
            candidates = searchSimilar(
                    request.schoolId(),
                    validateEmbedding(request.embedding()),
                    normalizeTopK(request.topK()));
            if (candidates.isEmpty()) {
                result = "NOT_MATCHED";
            } else {
                FaceSearchResult best = candidates.get(0);
                detectedStudentId = best.studentId();
                matchedProfileId = best.faceProfileId();
                confidence = best.confidence();
                BigDecimal threshold = request.matchThreshold() == null ? DEFAULT_MATCH_THRESHOLD : request.matchThreshold();
                if (confidence.compareTo(threshold) >= 0) {
                    result = "MATCHED";
                } else if (confidence.compareTo(LOW_CONFIDENCE_THRESHOLD) >= 0) {
                    result = "LOW_CONFIDENCE";
                } else {
                    result = "NOT_MATCHED";
                    detectedStudentId = null;
                    matchedProfileId = null;
                }
            }
        }

        int elapsedMs = (int) Math.min(Integer.MAX_VALUE, Duration.between(startedAt, Instant.now()).toMillis());
        FaceAttendanceMatchLog log = new FaceAttendanceMatchLog();
        log.setTourId(request.tourId());
        log.setSchoolId(request.schoolId());
        log.setCheckpointId(request.checkpointId());
        log.setAttendanceSessionId(request.attendanceSessionId());
        log.setInputImageUrl(request.inputImageUrl());
        log.setDetectedStudentId(detectedStudentId);
        log.setMatchedFaceProfileId(matchedProfileId);
        log.setConfidence(confidence);
        log.setResult(result);
        log.setProcessedBy(actorId);
        log.setProcessingTimeMs(elapsedMs);
        log = attendanceMatchLogRepository.save(log);
        updateAttendanceRecordFromCapture(request.attendanceSessionId(), detectedStudentId, log.getId(), result, confidence);

        Map<String, Object> attendancePayload = new LinkedHashMap<>();
        attendancePayload.put("logId", log.getId());
        attendancePayload.put("tourId", request.tourId());
        attendancePayload.put("schoolId", request.schoolId());
        attendancePayload.put("checkpointId", request.checkpointId());
        attendancePayload.put("attendanceSessionId", request.attendanceSessionId());
        attendancePayload.put("result", result);
        attendancePayload.put("detectedStudentId", detectedStudentId);
        attendancePayload.put("confidence", confidence);
        publishOutbox("FACE_ATTENDANCE_CAPTURED", "FACE_ATTENDANCE_MATCH_LOG", log.getId(), attendancePayload);

        return new FaceAttendanceCaptureResponse(
                log.getId(),
                result,
                detectedStudentId,
                matchedProfileId,
                confidence,
                elapsedMs,
                candidates);
    }

    private void updateAttendanceRecordFromCapture(
            UUID attendanceSessionId,
            UUID detectedStudentId,
            UUID logId,
            String result,
            BigDecimal confidence) {
        if (attendanceSessionId == null || detectedStudentId == null) {
            return;
        }

        String finalStatus = "MATCHED".equals(result) ? "PRESENT" : "PENDING";
        String method = "MATCHED".equals(result) ? "FACE_RECOGNITION" : "LOW_CONFIDENCE";
        jdbcTemplate.update("""
                UPDATE attendance_records
                SET final_status = ?,
                    method = ?,
                    confidence = ?,
                    source_match_log_id = ?,
                    recorded_at = CASE WHEN ? = 'PRESENT' THEN now() ELSE recorded_at END,
                    updated_at = now()
                WHERE session_id = ?
                  AND student_id = ?
                  AND EXISTS (
                      SELECT 1
                      FROM attendance_sessions s
                      WHERE s.id = ?
                        AND s.status = 'OPEN'
                  )
                """,
                finalStatus,
                method,
                confidence,
                logId,
                finalStatus,
                attendanceSessionId,
                detectedStudentId,
                attendanceSessionId);
    }

    private FaceProfile newProfile(FaceEnrollmentRequest request) {
        FaceProfile profile = new FaceProfile();
        profile.setStudentId(request.studentId());
        profile.setSchoolId(request.schoolId());
        profile.setConsentScope("FACE_ATTENDANCE");
        profile.setConsentRecordId(request.consentRecordId());
        profile.setStatus("NOT_ENROLLED");
        return profile;
    }

    private FaceStatusResponse toStatusResponse(FaceProfile profile) {
        return new FaceStatusResponse(
                profile.getId(),
                profile.getStudentId(),
                profile.getSchoolId(),
                profile.getStatus(),
                profile.getConsentScope(),
                profile.getConsentRecordId(),
                faceSampleRepository.countByFaceProfileId(profile.getId()),
                countEmbeddings(profile.getId()));
    }

    private FaceModel resolveModel(FaceEnrollmentRequest request, int embeddingDimension) {
        if (request.modelId() != null) {
            FaceModel model = faceModelRepository.findById(request.modelId())
                    .orElseThrow(() -> new AppException("FACE-002", "Face model not found", HttpStatus.BAD_REQUEST));
            assertDimension(model, embeddingDimension);
            return model;
        }

        String modelName = StringUtils.hasText(request.modelName()) ? request.modelName() : DEFAULT_MODEL_NAME;
        String modelVersion = StringUtils.hasText(request.modelVersion()) ? request.modelVersion() : DEFAULT_MODEL_VERSION;
        return faceModelRepository.findByModelNameAndModelVersion(modelName, modelVersion)
                .map(model -> {
                    assertDimension(model, embeddingDimension);
                    return model;
                })
                .orElseGet(() -> createModel(modelName, modelVersion, embeddingDimension));
    }

    private FaceModel createModel(String modelName, String modelVersion, int embeddingDimension) {
        FaceModel model = new FaceModel();
        model.setModelName(modelName);
        model.setModelVersion(modelVersion);
        model.setEmbeddingDimension(embeddingDimension);
        model.setDistanceMetric("COSINE");
        model.setActive(true);
        return faceModelRepository.save(model);
    }

    private void assertDimension(FaceModel model, int embeddingDimension) {
        if (model.getEmbeddingDimension() != embeddingDimension) {
            throw new AppException(
                    "FACE-003",
                    "Embedding dimension does not match selected face model",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private UUID insertEmbedding(
            UUID profileId,
            UUID sampleId,
            UUID modelId,
            String vectorLiteral,
            BigDecimal qualityScore,
            boolean primary) {
        UUID embeddingId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO face_vector.face_embedding
                    (id, face_profile_id, face_sample_id, model_id, embedding, quality_score, is_primary, status, created_at)
                VALUES
                    (?, ?, ?, ?, ?::vector, ?, ?, 'ACTIVE', now())
                """,
                embeddingId,
                profileId,
                sampleId,
                modelId,
                vectorLiteral,
                qualityScore,
                primary);
        return embeddingId;
    }

    private long countEmbeddings(UUID profileId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM face_vector.face_embedding WHERE face_profile_id = ? AND status = 'ACTIVE'",
                Long.class,
                profileId);
        return count == null ? 0 : count;
    }

    private List<FaceSearchResult> searchSimilar(UUID schoolId, List<Double> embedding, int topK) {
        String vector = vectorLiteral(embedding);
        return jdbcTemplate.query("""
                SELECT
                    fp.student_id,
                    fp.id AS face_profile_id,
                    fe.id AS embedding_id,
                    ((fe.embedding <=> ?::vector))::numeric AS distance,
                    (1 - (fe.embedding <=> ?::vector))::numeric AS confidence
                FROM face_vector.face_embedding fe
                JOIN face_vector.face_profile fp ON fp.id = fe.face_profile_id
                WHERE fp.school_id = ?
                  AND fp.status = 'ACTIVE'
                  AND fe.status = 'ACTIVE'
                ORDER BY fe.embedding <=> ?::vector
                LIMIT ?
                """,
                (rs, rowNum) -> new FaceSearchResult(
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("face_profile_id", UUID.class),
                        rs.getObject("embedding_id", UUID.class),
                        scale(rs.getBigDecimal("confidence")),
                        scale(rs.getBigDecimal("distance"))),
                vector,
                vector,
                schoolId,
                vector,
                topK);
    }

    private int normalizeTopK(Integer topK) {
        if (topK == null) {
            return DEFAULT_TOP_K;
        }
        return Math.max(1, Math.min(MAX_TOP_K, topK));
    }

    private List<Double> validateEmbedding(List<Double> embedding) {
        if (embedding == null || embedding.isEmpty()) {
            throw new AppException("FACE-004", "Embedding is required", HttpStatus.BAD_REQUEST);
        }
        for (Double value : embedding) {
            if (value == null || value.isNaN() || value.isInfinite()) {
                throw new AppException("FACE-005", "Embedding contains invalid values", HttpStatus.BAD_REQUEST);
            }
        }
        return embedding;
    }

    private String vectorLiteral(List<Double> embedding) {
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < embedding.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(String.format(Locale.US, "%.10f", embedding.get(i)));
        }
        return builder.append(']').toString();
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(6, RoundingMode.HALF_UP);
    }

    private void publishOutbox(String eventType, String aggregateType, UUID aggregateId, Map<String, Object> payload) {
        Map<String, Object> cleanPayload = new LinkedHashMap<>();
        payload.forEach((key, value) -> {
            if (value != null) {
                cleanPayload.put(key, value);
            }
        });
        try {
            jdbcTemplate.update("""
                    INSERT INTO face_vector.elasticsearch_sync_outbox
                        (id, event_type, aggregate_type, aggregate_id, payload, sync_status, retry_count, created_at)
                    VALUES
                        (?, ?, ?, ?, ?::jsonb, 'PENDING', 0, now())
                    """,
                    UUID.randomUUID(),
                    eventType,
                    aggregateType,
                    aggregateId,
                    objectMapper.writeValueAsString(cleanPayload));
        } catch (JsonProcessingException exception) {
            throw new AppException("FACE-006", "Unable to serialize face outbox payload", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
