package com.ventourkids.features.facevector.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureRequest;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureResponse;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
import com.ventourkids.features.facevector.dto.FaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceImageUploadResponse;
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
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.features.media.dto.InsightFaceEmbeddingResponse;
import com.ventourkids.features.media.service.InsightFaceClient;
import com.ventourkids.features.media.service.InsightFaceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FaceVectorService {
    private static final Logger log = LoggerFactory.getLogger(FaceVectorService.class);
    private static final String DEFAULT_MODEL_NAME = "InsightFace";
    private static final String DEFAULT_MODEL_VERSION = "default";
    private static final BigDecimal DEFAULT_MATCH_THRESHOLD = new BigDecimal("0.72");
    private static final BigDecimal LOW_CONFIDENCE_THRESHOLD = new BigDecimal("0.50");
    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;
    private static final Set<String> IMAGE_MIME_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final long MAX_UPLOAD_SIZE_BYTES = 10L * 1024L * 1024L;

    private final FaceProfileRepository faceProfileRepository;
    private final FaceSampleRepository faceSampleRepository;
    private final FaceModelRepository faceModelRepository;
    private final FaceAttendanceMatchLogRepository attendanceMatchLogRepository;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final InsightFaceClient insightFaceClient;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final S3Client s3Client;
    private final String bucketName;

    public FaceVectorService(
            FaceProfileRepository faceProfileRepository,
            FaceSampleRepository faceSampleRepository,
            FaceModelRepository faceModelRepository,
            FaceAttendanceMatchLogRepository attendanceMatchLogRepository,
            DocumentMetadataRepository documentMetadataRepository,
            InsightFaceClient insightFaceClient,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            S3Client s3Client,
            @Value("${aws.s3.bucket:${aws.bucket-name:ventourkids-local}}") String bucketName) {
        this.faceProfileRepository = faceProfileRepository;
        this.faceSampleRepository = faceSampleRepository;
        this.faceModelRepository = faceModelRepository;
        this.attendanceMatchLogRepository = attendanceMatchLogRepository;
        this.documentMetadataRepository = documentMetadataRepository;
        this.insightFaceClient = insightFaceClient;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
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
        faceProfileRepository.flush();
        faceSampleRepository.flush();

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

    @Transactional
    public FaceImageUploadResponse uploadEnrollmentImage(UUID studentId, MultipartFile file) {
        validateFaceImageUpload(studentId, file);
        byte[] bytes = readUpload(file);
        String safeName = sanitizeFilename(file.getOriginalFilename());
        String mimeType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : "application/octet-stream";
        String objectKey = "face-enrollment/students/" + studentId + "/" + UUID.randomUUID() + "-" + safeName;
        String checksum = sha256(bytes);
        String eTag;
        try {
            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(objectKey)
                    .contentType(mimeType)
                    .build();
            eTag = s3Client.putObject(putObjectRequest, RequestBody.fromBytes(bytes)).eTag();
        } catch (RuntimeException exception) {
            log.warn("Unable to store face image in S3 bucket {} with key {}", bucketName, objectKey, exception);
            throw new AppException("FACE-012", "Unable to store face image", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setStorageProvider("S3");
        metadata.setBucketName(bucketName);
        metadata.setObjectKey(objectKey);
        metadata.setOriginalFilename(safeName);
        metadata.setMimeType(mimeType);
        metadata.setSizeBytes(bytes.length);
        metadata.setChecksumSha256(checksum);
        metadata.setEtag(eTag);
        metadata.setVisibility("PRIVATE");
        metadata = documentMetadataRepository.save(metadata);

        FaceEmbeddingProbe embeddingProbe = extractFirstEmbedding(bytes, safeName);
        InsightFaceEmbeddingResponse.DetectedFace firstFace = embeddingProbe.firstFace();
        String imageUrl = "s3://" + bucketName + "/" + objectKey;
        return new FaceImageUploadResponse(
                metadata.getId(),
                imageUrl,
                metadata.getStorageProvider(),
                safeName,
                mimeType,
                bytes.length,
                checksum,
                embeddingProbe.detectedFaceCount(),
                firstFace == null ? null : firstFace.embedding(),
                firstFace == null ? null : firstFace.providerFaceId(),
                firstFace == null ? null : firstFace.boundingBox());
    }

    @Transactional
    public FaceEnrollmentResponse enrollWithImage(
            UUID actorId,
            UUID studentId,
            UUID schoolId,
            UUID consentRecordId,
            MultipartFile file,
            String pose,
            BigDecimal qualityScore,
            BigDecimal blurScore,
            BigDecimal brightnessScore,
            Boolean accepted,
            Instant capturedAt,
            UUID modelId,
            String modelName,
            String modelVersion,
            List<Double> embedding,
            Boolean primaryEmbedding) {
        FaceImageUploadResponse upload = uploadEnrollmentImage(studentId, file);
        List<Double> resolvedEmbedding = embedding == null || embedding.isEmpty() ? upload.embedding() : embedding;
        FaceEnrollmentRequest request = new FaceEnrollmentRequest(
                studentId,
                schoolId,
                consentRecordId,
                upload.imageUrl(),
                upload.storageProvider(),
                StringUtils.hasText(pose) ? pose : "FRONTAL",
                qualityScore,
                blurScore,
                brightnessScore,
                accepted,
                capturedAt,
                modelId,
                modelName,
                modelVersion,
                resolvedEmbedding,
                primaryEmbedding);
        return enroll(actorId, request);
    }

    @Transactional(readOnly = true)
    public List<FaceSearchResult> search(FaceSearchRequest request) {
        return searchSimilar(request.schoolId(), validateEmbedding(request.embedding()), normalizeTopK(request.topK()));
    }

    @Transactional
    public FaceAttendanceCaptureResponse captureAttendance(UUID actorId, FaceAttendanceCaptureRequest request) {
        assertAttendanceSessionOpen(request.attendanceSessionId());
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

    private void assertAttendanceSessionOpen(UUID attendanceSessionId) {
        if (attendanceSessionId == null) {
            return;
        }
        try {
            String status = jdbcTemplate.queryForObject(
                    "SELECT status FROM attendance_sessions WHERE id = ?",
                    String.class,
                    attendanceSessionId);
            if (!"OPEN".equals(status)) {
                throw new AppException("ATT-003", "Attendance session is already closed", HttpStatus.CONFLICT);
            }
        } catch (EmptyResultDataAccessException exception) {
            throw new AppException("ATT-001", "Attendance session not found", HttpStatus.NOT_FOUND);
        }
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
                INSERT INTO face_embedding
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
                "SELECT count(*) FROM face_embedding WHERE face_profile_id = ? AND status = 'ACTIVE'",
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
                FROM face_embedding fe
                JOIN face_profile fp ON fp.id = fe.face_profile_id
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

    private void validateFaceImageUpload(UUID studentId, MultipartFile file) {
        if (studentId == null) {
            throw new AppException("FACE-007", "Student ID is required", HttpStatus.BAD_REQUEST);
        }
        if (file == null || file.isEmpty()) {
            throw new AppException("FACE-008", "Face image is required", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > MAX_UPLOAD_SIZE_BYTES) {
            throw new AppException("FACE-009", "Face image must be 10MB or smaller", HttpStatus.BAD_REQUEST);
        }
        String contentType = file.getContentType();
        if (!StringUtils.hasText(contentType) || !IMAGE_MIME_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new AppException("FACE-010", "Only JPEG, PNG, or WebP face images are supported", HttpStatus.BAD_REQUEST);
        }
    }

    private byte[] readUpload(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new AppException("FACE-013", "Unable to read face image", HttpStatus.BAD_REQUEST);
        }
    }

    private FaceEmbeddingProbe extractFirstEmbedding(byte[] bytes, String filename) {
        try {
            List<InsightFaceEmbeddingResponse.DetectedFace> faces = insightFaceClient.embed(bytes, filename).safeFaces();
            InsightFaceEmbeddingResponse.DetectedFace firstFace = faces.stream()
                    .filter(face -> face.embedding() != null && !face.embedding().isEmpty())
                    .findFirst()
                    .orElse(null);
            return new FaceEmbeddingProbe(faces.size(), firstFace);
        } catch (InsightFaceUnavailableException exception) {
            log.warn("InsightFace embedding skipped for face enrollment upload: {}", exception.getMessage());
            return new FaceEmbeddingProbe(0, null);
        }
    }

    private record FaceEmbeddingProbe(
            int detectedFaceCount,
            InsightFaceEmbeddingResponse.DetectedFace firstFace
    ) {
    }

    private String sanitizeFilename(String originalFilename) {
        String filename = StringUtils.hasText(originalFilename) ? originalFilename : "face.jpg";
        return filename.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", exception);
        }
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
                    INSERT INTO elasticsearch_sync_outbox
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
