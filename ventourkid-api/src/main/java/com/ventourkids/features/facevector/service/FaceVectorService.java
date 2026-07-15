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
import com.ventourkids.features.facevector.repository.FaceAttendanceMatchLogRepository;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.features.media.dto.InsightFaceEmbeddingResponse;
import com.ventourkids.features.media.service.InsightFaceClient;
import com.ventourkids.features.media.service.InsightFaceUnavailableException;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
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
import java.sql.Timestamp;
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
    private static final BigDecimal DEFAULT_MATCH_THRESHOLD = new BigDecimal("0.72");
    private static final BigDecimal LOW_CONFIDENCE_THRESHOLD = new BigDecimal("0.50");
    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;
    private static final Set<String> IMAGE_MIME_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final long MAX_UPLOAD_SIZE_BYTES = 10L * 1024L * 1024L;

    private final FaceAttendanceMatchLogRepository attendanceMatchLogRepository;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final InsightFaceClient insightFaceClient;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final S3Client s3Client;
    private final String bucketName;
    private final KafkaEventPublisher kafkaEventPublisher;

    public FaceVectorService(
            FaceAttendanceMatchLogRepository attendanceMatchLogRepository,
            DocumentMetadataRepository documentMetadataRepository,
            InsightFaceClient insightFaceClient,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            S3Client s3Client,
            @Value("${aws.s3.bucket:${aws.bucket-name:ventourkids-local}}") String bucketName,
            KafkaEventPublisher kafkaEventPublisher) {
        this.attendanceMatchLogRepository = attendanceMatchLogRepository;
        this.documentMetadataRepository = documentMetadataRepository;
        this.insightFaceClient = insightFaceClient;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
        this.kafkaEventPublisher = kafkaEventPublisher;
    }

    @Transactional(readOnly = true)
    public FaceStatusResponse getStatus(UUID studentId) {
        return toStatusResponse(resolveRosterStudent(studentId));
    }

    @Transactional
    public FaceEnrollmentResponse enroll(UUID actorId, FaceEnrollmentRequest request) {
        boolean accepted = request.accepted() == null || request.accepted();
        RosterFaceRow roster = resolveRosterStudent(request.studentId(), request.schoolId());
        if (accepted) {
            updateRosterProfileImage(roster.rosterStudentId(), request.imageUrl(), request.capturedAt());
        }

        UUID embeddingId = null;
        int embeddingDimension = 0;
        if (accepted && request.embedding() != null && !request.embedding().isEmpty()) {
            List<Double> embedding = validateEmbedding(request.embedding());
            embeddingDimension = embedding.size();
            embeddingId = insertEmbedding(
                    roster.rosterStudentId(),
                    vectorLiteral(embedding),
                    request.qualityScore(),
                    request.primaryEmbedding() == null || request.primaryEmbedding());
        }

        String status = embeddingId != null ? "ACTIVE" : (accepted ? "ENROLLING" : "NOT_ENROLLED");
        publishOutbox("FACE_ENROLLMENT_SAVED", "ROSTER_STUDENT", roster.rosterStudentId(), Map.of(
                "rosterStudentId", roster.rosterStudentId(),
                "studentId", roster.rosterStudentId(),
                "schoolId", roster.schoolId(),
                "accepted", accepted,
                "imageStoredOnRoster", StringUtils.hasText(request.imageUrl()),
                "embeddingStored", embeddingId != null));

        return new FaceEnrollmentResponse(
                roster.rosterStudentId(),
                embeddingId,
                roster.rosterStudentId(),
                roster.schoolId(),
                status,
                accepted,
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
        UUID detectedRosterStudentId = null;
        UUID matchedRosterStudentId = null;
        BigDecimal confidence = null;

        if (request.embedding() != null && !request.embedding().isEmpty()) {
            candidates = searchSimilar(
                    request.schoolId(),
                    request.tourId(),
                    request.groupId(),
                    validateEmbedding(request.embedding()),
                    normalizeTopK(request.topK()));
            if (candidates.isEmpty()) {
                result = "NOT_MATCHED";
            } else {
                FaceSearchResult best = candidates.get(0);
                detectedRosterStudentId = best.rosterStudentId();
                matchedRosterStudentId = best.rosterStudentId();
                confidence = best.confidence();
                BigDecimal threshold = request.matchThreshold() == null ? DEFAULT_MATCH_THRESHOLD : request.matchThreshold();
                if (confidence.compareTo(threshold) >= 0) {
                    result = "MATCHED";
                } else if (confidence.compareTo(LOW_CONFIDENCE_THRESHOLD) >= 0) {
                    result = "LOW_CONFIDENCE";
                } else {
                    result = "NOT_MATCHED";
                    detectedRosterStudentId = null;
                    matchedRosterStudentId = null;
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
        log.setDetectedRosterStudentId(detectedRosterStudentId);
        log.setMatchedRosterStudentId(matchedRosterStudentId);
        log.setConfidence(confidence);
        log.setResult(result);
        log.setProcessedBy(actorId);
        log.setProcessingTimeMs(elapsedMs);
        log = attendanceMatchLogRepository.save(log);
        updateAttendanceRecordFromCapture(request.attendanceSessionId(), detectedRosterStudentId, log.getId(), result, confidence);

        Map<String, Object> attendancePayload = new LinkedHashMap<>();
        attendancePayload.put("logId", log.getId());
        attendancePayload.put("tourId", request.tourId());
        attendancePayload.put("schoolId", request.schoolId());
        attendancePayload.put("groupId", request.groupId());
        attendancePayload.put("checkpointId", request.checkpointId());
        attendancePayload.put("attendanceSessionId", request.attendanceSessionId());
        attendancePayload.put("result", result);
        attendancePayload.put("detectedRosterStudentId", detectedRosterStudentId);
        attendancePayload.put("matchedRosterStudentId", matchedRosterStudentId);
        attendancePayload.put("confidence", confidence);
        publishOutbox("FACE_ATTENDANCE_CAPTURED", "FACE_ATTENDANCE_MATCH_LOG", log.getId(), attendancePayload);
        kafkaEventPublisher.publishAttendanceEvent("FACE_CHECKED", attendancePayload);

        return new FaceAttendanceCaptureResponse(
                log.getId(),
                result,
                detectedRosterStudentId,
                matchedRosterStudentId,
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
            UUID detectedRosterStudentId,
            UUID logId,
            String result,
            BigDecimal confidence) {
        if (attendanceSessionId == null || detectedRosterStudentId == null) {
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
                  AND roster_student_id = ?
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
                detectedRosterStudentId,
                attendanceSessionId);
    }

    private FaceStatusResponse toStatusResponse(RosterFaceRow roster) {
        long embeddingCount = countEmbeddings(roster.rosterStudentId());
        long sampleCount = StringUtils.hasText(roster.profileImageUrl()) ? 1 : 0;
        String status = embeddingCount > 0 ? "ACTIVE" : (sampleCount > 0 ? "ENROLLING" : "NOT_ENROLLED");
        return new FaceStatusResponse(
                roster.rosterStudentId(),
                roster.rosterStudentId(),
                roster.schoolId(),
                status,
                "FACE_ATTENDANCE",
                null,
                sampleCount,
                embeddingCount);
    }

    private UUID insertEmbedding(
            UUID rosterStudentId,
            String vectorLiteral,
            BigDecimal qualityScore,
            boolean primary) {
        UUID embeddingId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO face_embedding
                    (id, roster_student_id, embedding, quality_score, is_primary, status, created_at)
                VALUES
                    (?, ?, ?::vector, ?, ?, 'ACTIVE', now())
                """,
                embeddingId,
                rosterStudentId,
                vectorLiteral,
                qualityScore,
                primary);
        return embeddingId;
    }

    private void updateRosterProfileImage(UUID rosterStudentId, String imageUrl, Instant capturedAt) {
        if (!StringUtils.hasText(imageUrl)) {
            return;
        }
        jdbcTemplate.update("""
                UPDATE booking_roster_students
                SET profile_image_url = ?,
                    profile_image_uploaded_at = COALESCE(?, now()),
                    updated_at = now()
                WHERE id = ?
                  AND roster_status = 'ACTIVE'
                """,
                imageUrl,
                capturedAt == null ? null : Timestamp.from(capturedAt),
                rosterStudentId);
    }

    private long countEmbeddings(UUID rosterStudentId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM face_embedding WHERE roster_student_id = ? AND status = 'ACTIVE'",
                Long.class,
                rosterStudentId);
        return count == null ? 0 : count;
    }

    private RosterFaceRow resolveRosterStudent(UUID studentId) {
        return resolveRosterStudent(studentId, null);
    }

    private RosterFaceRow resolveRosterStudent(UUID studentId, UUID schoolId) {
        List<Object> params = new java.util.ArrayList<>();
        params.add(studentId);
        String schoolFilter = "";
        if (schoolId != null) {
            schoolFilter = " AND school_id = ?";
            params.add(schoolId);
        }
        List<RosterFaceRow> rows = jdbcTemplate.query("""
                SELECT id, school_id, profile_image_url, profile_image_uploaded_at
                FROM booking_roster_students
                WHERE COALESCE(student_id, id) = ?
                  AND roster_status = 'ACTIVE'
                """ + schoolFilter + """
                ORDER BY updated_at DESC NULLS LAST
                LIMIT 1
                """,
                (rs, rowNum) -> new RosterFaceRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("school_id", UUID.class),
                        rs.getString("profile_image_url"),
                        rs.getTimestamp("profile_image_uploaded_at") == null
                                ? null
                                : rs.getTimestamp("profile_image_uploaded_at").toInstant()),
                params.toArray());
        if (rows.isEmpty()) {
            throw new AppException("FACE-001", "Roster student not found", HttpStatus.NOT_FOUND);
        }
        return rows.get(0);
    }

    private List<FaceSearchResult> searchSimilar(UUID schoolId, List<Double> embedding, int topK) {
        return searchSimilar(schoolId, null, null, embedding, topK);
    }

    private List<FaceSearchResult> searchSimilar(
            UUID schoolId,
            UUID tourId,
            UUID groupId,
            List<Double> embedding,
            int topK) {
        String vector = vectorLiteral(embedding);
        StringBuilder sql = new StringBuilder("""
                SELECT
                    brs.id AS student_id,
                    brs.id AS roster_student_id,
                    fe.id AS embedding_id,
                    ((fe.embedding <=> ?::vector))::numeric AS distance,
                    (1 - (fe.embedding <=> ?::vector))::numeric AS confidence
                FROM face_embedding fe
                JOIN booking_roster_students brs ON brs.id = fe.roster_student_id
                WHERE brs.school_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND fe.status = 'ACTIVE'
                """);
        List<Object> params = new java.util.ArrayList<>();
        params.add(vector);
        params.add(vector);
        params.add(schoolId);
        if (tourId != null) {
            sql.append("  AND brs.operation_plan_id = ?\n");
            params.add(tourId);
        }
        if (groupId != null) {
            sql.append("  AND brs.class_id = ?\n");
            params.add(groupId);
        }
        sql.append("""
                ORDER BY fe.embedding <=> ?::vector
                LIMIT ?
                """);
        params.add(vector);
        params.add(topK);
        return jdbcTemplate.query(sql.toString(),
                (rs, rowNum) -> new FaceSearchResult(
                        rs.getObject("student_id", UUID.class),
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("embedding_id", UUID.class),
                        scale(rs.getBigDecimal("confidence")),
                        scale(rs.getBigDecimal("distance"))),
                params.toArray());
    }

    private record RosterFaceRow(
            UUID rosterStudentId,
            UUID schoolId,
            String profileImageUrl,
            Instant profileImageUploadedAt
    ) {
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
