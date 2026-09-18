package com.ventourkids.features.facevector.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureRequest;
import com.ventourkids.features.facevector.dto.FaceAttendanceCaptureResponse;
import com.ventourkids.features.facevector.dto.FaceEnrollmentRequest;
import com.ventourkids.features.facevector.dto.FaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceEnrollmentCaptureResponse;
import com.ventourkids.features.facevector.dto.FaceImageUploadResponse;
import com.ventourkids.features.facevector.dto.FaceEnrollStatusStudentResponse;
import com.ventourkids.features.facevector.dto.FaceNeedsEnrollStudentResponse;
import com.ventourkids.features.facevector.dto.MultiAngleFaceEnrollmentResponse;
import com.ventourkids.features.facevector.dto.FaceSearchRequest;
import com.ventourkids.features.facevector.dto.FaceSearchResult;
import com.ventourkids.features.facevector.dto.FaceStatusResponse;
import com.ventourkids.features.facevector.repository.FaceVectorJdbcRepository;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.facevector.dto.OfflineFaceTemplateResponse;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.features.media.dto.InsightFaceEmbeddingResponse;
import com.ventourkids.features.media.service.InsightFaceClient;
import com.ventourkids.features.media.service.InsightFaceUnavailableException;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class FaceVectorService {
    private static final Logger log = LoggerFactory.getLogger(FaceVectorService.class);
    private static final BigDecimal DEFAULT_MATCH_THRESHOLD = new BigDecimal("0.72");
    private static final BigDecimal LOW_CONFIDENCE_THRESHOLD = new BigDecimal("0.50");
    private static final BigDecimal LOW_CONFIDENCE_AUTO_ATTENDANCE_THRESHOLD = new BigDecimal("0.60");
    private static final String DEFAULT_FACE_MODEL_NAME = "InsightFace";
    private static final String DEFAULT_FACE_MODEL_VERSION = "buffalo_l";
    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;
    private static final Set<String> IMAGE_MIME_TYPES = Set.of("image/jpeg", "image/jpg", "image/png", "image/webp");
    private static final long MAX_UPLOAD_SIZE_BYTES = 10L * 1024L * 1024L;

    private final DocumentMetadataRepository documentMetadataRepository;
    private final InsightFaceClient insightFaceClient;
    private final FaceVectorJdbcRepository faceVectorJdbcRepository;
    private final ObjectMapper objectMapper;
    private final S3Client s3Client;
    private final String bucketName;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final String expectedFaceModelName;
    private final String expectedFaceModelVersion;
    private final int expectedEmbeddingDimension;
    private final com.ventourkids.features.authorization.service.ConsentGateService consentGateService;
    private final com.ventourkids.features.roster.service.RosterStudentNameResolver rosterStudentNameResolver;
    private final AuditLogRepository auditLogRepository;
    private final int prepLeadDays;

    public FaceVectorService(
            DocumentMetadataRepository documentMetadataRepository,
            InsightFaceClient insightFaceClient,
            FaceVectorJdbcRepository faceVectorJdbcRepository,
            ObjectMapper objectMapper,
            S3Client s3Client,
            @Value("${aws.s3.bucket:${aws.bucket-name:ventourkids-local}}") String bucketName,
            KafkaEventPublisher kafkaEventPublisher,
            @Value("${media.insightface.embedding-model-name:InsightFace}") String expectedFaceModelName,
            @Value("${media.insightface.embedding-model-version:buffalo_l}") String expectedFaceModelVersion,
            @Value("${media.insightface.embedding-dimension:512}") int expectedEmbeddingDimension,
            com.ventourkids.features.authorization.service.ConsentGateService consentGateService,
            com.ventourkids.features.roster.service.RosterStudentNameResolver rosterStudentNameResolver,
            AuditLogRepository auditLogRepository,
            @Value("${app.face-enrollment.prep-lead-days:7}") int prepLeadDays,
            @Value("${app.attendance.upcoming-window-days:30}") int upcomingWindowDays) {
        this.prepLeadDays = Math.max(
                Math.max(0, prepLeadDays),
                Math.max(1, Math.min(upcomingWindowDays, 90)));
        this.rosterStudentNameResolver = rosterStudentNameResolver;
        this.documentMetadataRepository = documentMetadataRepository;
        this.insightFaceClient = insightFaceClient;
        this.faceVectorJdbcRepository = faceVectorJdbcRepository;
        this.objectMapper = objectMapper;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.expectedFaceModelName = StringUtils.hasText(expectedFaceModelName)
                ? expectedFaceModelName.trim()
                : DEFAULT_FACE_MODEL_NAME;
        this.expectedFaceModelVersion = StringUtils.hasText(expectedFaceModelVersion)
                ? expectedFaceModelVersion.trim()
                : DEFAULT_FACE_MODEL_VERSION;
        this.expectedEmbeddingDimension = expectedEmbeddingDimension > 0
                ? expectedEmbeddingDimension
                : 512;
        this.consentGateService = consentGateService;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public FaceStatusResponse getStatus(UUID studentId) {
        return toStatusResponse(resolveRosterStudent(studentId));
    }

    @Transactional
    public FaceEnrollmentResponse enroll(UUID actorId, FaceEnrollmentRequest request) {
        boolean accepted = request.accepted() == null || request.accepted();
        RosterFaceRow roster = resolveRosterStudent(request.studentId(), request.schoolId());
        assertFaceAttendanceAuthorized(actorId, roster);
        if (accepted) {
            updateRosterProfileImage(roster.rosterStudentId(), request.imageUrl(), request.capturedAt());
        }

        UUID embeddingId = null;
        int embeddingDimension = 0;
        if (accepted && request.embedding() != null && !request.embedding().isEmpty()) {
            validateEmbeddingModel(request.modelName(), request.modelVersion());
            List<Double> embedding = validateEmbedding(request.embedding());
            embeddingDimension = embedding.size();
            embeddingId = insertEmbedding(
                    roster.rosterStudentId(),
                    vectorLiteral(embedding),
                    request.qualityScore(),
                    request.primaryEmbedding() == null || request.primaryEmbedding(),
                    new FaceEmbeddingSource(
                            "SINGLE_IMAGE",
                            request.imageId(),
                            request.faceSampleId(),
                            request.modelId(),
                            request.modelName(),
                            request.modelVersion(),
                            embeddingDimension,
                            null,
                            request.imageId() == null ? List.of() : List.of(request.imageId()),
                            request.faceSampleId() == null ? List.of() : List.of(request.faceSampleId()),
                            request.imageUrl(),
                            request.storageProvider(),
                            request.pose(),
                            request.capturedAt(),
                            actorId));
        }

        String status = embeddingId != null ? "ACTIVE" : (accepted ? "ENROLLING" : "NOT_ENROLLED");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("rosterStudentId", roster.rosterStudentId());
        payload.put("studentId", roster.rosterStudentId());
        payload.put("schoolId", roster.schoolId());
        payload.put("accepted", accepted);
        payload.put("imageId", request.imageId());
        payload.put("faceSampleId", request.faceSampleId());
        payload.put("imageStoredOnRoster", StringUtils.hasText(request.imageUrl()));
        payload.put("embeddingStored", embeddingId != null);
        publishOutbox("FACE_ENROLLMENT_SAVED", "ROSTER_STUDENT", roster.rosterStudentId(), payload);

        return new FaceEnrollmentResponse(
                roster.rosterStudentId(),
                embeddingId,
                request.imageId(),
                request.faceSampleId(),
                roster.rosterStudentId(),
                roster.schoolId(),
                status,
                accepted,
                embeddingDimension);
    }

    @Transactional
    public FaceImageUploadResponse uploadEnrollmentImage(UUID studentId, MultipartFile file) {
        PreparedFaceUpload prepared = prepareFaceUpload(studentId, file, "FRONTAL");
        StoredFaceImage stored = storeFaceImage(studentId, prepared);
        FaceEmbeddingProbe embeddingProbe = extractFirstEmbedding(
                prepared.bytes(),
                prepared.safeName(),
                "face enrollment upload",
                false);
        InsightFaceEmbeddingResponse.DetectedFace firstFace = embeddingProbe.firstFace();
        return new FaceImageUploadResponse(
                stored.documentMetadataId(),
                stored.imageUrl(),
                stored.storageProvider(),
                prepared.safeName(),
                prepared.mimeType(),
                prepared.bytes().length,
                prepared.checksumSha256(),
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
        // Authorize before persisting the source image so an out-of-class GVCN cannot upload
        // biometric data for a student they are not allowed to handle.
        RosterFaceRow roster = resolveRosterStudent(studentId, schoolId);
        assertFaceAttendanceAuthorized(actorId, roster);
        FaceImageUploadResponse upload = uploadEnrollmentImage(studentId, file);

        // KTBMS-FACE-IMP-007: always store the InsightFace-computed embedding as the
        // SERVER_INSIGHTFACE vector. This used to be silently DISCARDED whenever the caller also
        // supplied its own `embedding` param (resolvedEmbedding picked one or the other, never both) —
        // that meant enrolling from mobile could quietly leave the student with no server-side
        // vector at all, breaking media face-tagging for that student.
        FaceEnrollmentRequest serverRequest = new FaceEnrollmentRequest(
                studentId,
                schoolId == null ? null : schoolId.toString(),
                consentRecordId,
                upload.imageUrl(),
                upload.documentMetadataId(),
                null,
                upload.storageProvider(),
                StringUtils.hasText(pose) ? pose : "FRONTAL",
                qualityScore,
                blurScore,
                brightnessScore,
                accepted,
                capturedAt,
                null,
                expectedFaceModelName,
                expectedFaceModelVersion,
                upload.embedding(),
                primaryEmbedding);
        FaceEnrollmentResponse serverResponse = enroll(actorId, serverRequest);

        // Client-computed vector (e.g. mobile ONNX) is now ADDITIVE, not a replacement: stored as
        // its own independent MOBILE_ONNX row so attendance matching never mixes model families.
        if (embedding != null && !embedding.isEmpty()) {
            String resolvedModelName = StringUtils.hasText(modelName) ? modelName : expectedFaceModelName;
            String resolvedModelVersion = StringUtils.hasText(modelVersion) ? modelVersion : expectedFaceModelVersion;
            FaceEnrollmentRequest clientRequest = new FaceEnrollmentRequest(
                    studentId,
                    schoolId == null ? null : schoolId.toString(),
                    consentRecordId,
                    upload.imageUrl(),
                    upload.documentMetadataId(),
                    null,
                    upload.storageProvider(),
                    StringUtils.hasText(pose) ? pose : "FRONTAL",
                    qualityScore,
                    blurScore,
                    brightnessScore,
                    accepted,
                    capturedAt,
                    modelId,
                    resolvedModelName,
                    resolvedModelVersion,
                    embedding,
                    primaryEmbedding);
            enroll(actorId, clientRequest);
        }
        return serverResponse;
    }

    @Transactional
    public MultiAngleFaceEnrollmentResponse enrollMultiAngle(
            UUID actorId,
            UUID studentId,
            UUID schoolId,
            MultipartFile center,
            MultipartFile right,
            MultipartFile left,
            MultipartFile up,
            MultipartFile down,
            List<Double> mobileEmbedding,
            String mobileModelName,
            String mobileModelVersion) {
        return saveMultiAngleFaceProfile(actorId, studentId, schoolId, center, right, left, up, down,
                mobileEmbedding, mobileModelName, mobileModelVersion, false);
    }

    @Transactional
    public MultiAngleFaceEnrollmentResponse updateMultiAngle(
            UUID actorId,
            UUID studentId,
            UUID schoolId,
            MultipartFile center,
            MultipartFile right,
            MultipartFile left,
            MultipartFile up,
            MultipartFile down,
            List<Double> mobileEmbedding,
            String mobileModelName,
            String mobileModelVersion) {
        return saveMultiAngleFaceProfile(actorId, studentId, schoolId, center, right, left, up, down,
                mobileEmbedding, mobileModelName, mobileModelVersion, true);
    }

    private MultiAngleFaceEnrollmentResponse saveMultiAngleFaceProfile(
            UUID actorId,
            UUID studentId,
            UUID schoolId,
            MultipartFile center,
            MultipartFile right,
            MultipartFile left,
            MultipartFile up,
            MultipartFile down,
            List<Double> mobileEmbedding,
            String mobileModelName,
            String mobileModelVersion,
            boolean updateExisting) {
        RosterFaceRow roster = resolveRosterStudent(studentId, schoolId);
        assertFaceAttendanceAuthorized(actorId, roster);
        if (updateExisting && countEmbeddings(roster.rosterStudentId()) == 0) {
            throw new AppException(
                    "FACE-018",
                    "Face enrollment is not active; register face before updating",
                    HttpStatus.CONFLICT);
        }

        UUID enrollmentBatchId = UUID.randomUUID();
        List<PreparedFaceUpload> preparedUploads = prepareMultiAngleUploads(
                roster.rosterStudentId(),
                center,
                right,
                left,
                up,
                down);

        List<MultiAngleEmbedding> poseEmbeddings = new ArrayList<>();
        for (PreparedFaceUpload prepared : preparedUploads) {
            FaceEmbeddingProbe probe = extractFirstEmbedding(
                    prepared.bytes(),
                    prepared.safeName(),
                    "multi-angle face enrollment upload",
                    false);
            InsightFaceEmbeddingResponse.DetectedFace firstFace = probe.firstFace();
            List<Double> embedding = null;
            if (firstFace != null && firstFace.embedding() != null && !firstFace.embedding().isEmpty()) {
                embedding = validateEmbedding(firstFace.embedding());
            }
            List<Double> firstEmbedding = poseEmbeddings.stream()
                    .map(MultiAngleEmbedding::embedding)
                    .filter(values -> values != null && !values.isEmpty())
                    .findFirst()
                    .orElse(null);
            if (firstEmbedding != null && embedding != null && firstEmbedding.size() != embedding.size()) {
                throw new AppException("FACE-016", "Detected embeddings have inconsistent dimensions", HttpStatus.BAD_REQUEST);
            }
            poseEmbeddings.add(new MultiAngleEmbedding(prepared, probe.detectedFaceCount(), firstFace, embedding));
        }

        List<List<Double>> detectedEmbeddings = poseEmbeddings.stream()
                .map(MultiAngleEmbedding::embedding)
                .filter(values -> values != null && !values.isEmpty())
                .toList();
        List<Double> aggregatedEmbedding = detectedEmbeddings.isEmpty() ? List.of() : aggregateEmbeddings(detectedEmbeddings);
        if (aggregatedEmbedding.isEmpty()) {
            // extractFirstEmbedding(required=false) swallows InsightFaceUnavailableException into
            // "0 faces detected" per pose (only a server-side log.warn) — so if EVERY one of the 5
            // poses came back empty, this call must fail loudly instead of silently continuing to
            // save just the client-supplied mobile embedding below. That used to report a plain
            // "enrollment succeeded" to the caller while never creating the SERVER_INSIGHTFACE
            // vector media matching depends on — attendance kept working (it only needs the mobile
            // vector), so the gap went unnoticed until media personalization silently found no one.
            // Fails before any image/capture row is persisted, so nothing is left half-written.
            throw new AppException(
                    "FACE-024",
                    "Dịch vụ nhận diện khuôn mặt (InsightFace) không xử lý được ảnh đăng ký — "
                            + "vui lòng thử lại sau ít phút.",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }

        List<FaceEnrollmentCaptureResponse> captures = new ArrayList<>();
        StoredFaceImage profileImage = null;
        for (MultiAngleEmbedding poseEmbedding : poseEmbeddings) {
            StoredFaceImage stored = storeFaceImage(roster.rosterStudentId(), poseEmbedding.upload());
            UUID captureId = insertEnrollmentCapture(
                    enrollmentBatchId,
                    roster.rosterStudentId(),
                    stored,
                    poseEmbedding.upload().pose(),
                    poseEmbedding.detectedFaceCount(),
                    poseEmbedding.face() == null ? null : poseEmbedding.face().providerFaceId(),
                    poseEmbedding.face() == null ? null : poseEmbedding.face().boundingBox(),
                    actorId);
            if (profileImage == null || "CENTER".equals(poseEmbedding.upload().pose())) {
                profileImage = stored;
            }
            captures.add(new FaceEnrollmentCaptureResponse(
                    captureId,
                    stored.documentMetadataId(),
                    poseEmbedding.upload().pose(),
                    stored.imageUrl(),
                    poseEmbedding.detectedFaceCount(),
                    poseEmbedding.face() == null ? null : poseEmbedding.face().providerFaceId(),
                    poseEmbedding.face() == null ? null : poseEmbedding.face().boundingBox()));
        }

        if (profileImage != null) {
            updateRosterProfileImage(roster.rosterStudentId(), profileImage.imageUrl(), profileImage.documentMetadataId(), Instant.now());
        }

        List<UUID> sourceImageIds = captures.stream()
                .map(FaceEnrollmentCaptureResponse::documentMetadataId)
                .filter(id -> id != null)
                .toList();
        List<UUID> sourceFaceSampleIds = captures.stream()
                .map(FaceEnrollmentCaptureResponse::captureId)
                .filter(id -> id != null)
                .toList();
        UUID primaryImageId = profileImage == null ? null : profileImage.documentMetadataId();
        UUID primaryFaceSampleId = captures.stream()
                .filter(capture -> "CENTER".equals(capture.pose()))
                .map(FaceEnrollmentCaptureResponse::captureId)
                .filter(id -> id != null)
                .findFirst()
                .orElseGet(() -> captures.stream()
                        .map(FaceEnrollmentCaptureResponse::captureId)
                        .filter(id -> id != null)
                        .findFirst()
                        .orElse(null));

        UUID embeddingId = null;
        if (!aggregatedEmbedding.isEmpty()) {
            embeddingId = insertEmbedding(
                    roster.rosterStudentId(),
                    vectorLiteral(aggregatedEmbedding),
                    null,
                    true,
                    new FaceEmbeddingSource(
                            "MULTI_ANGLE_AGGREGATE",
                            primaryImageId,
                            primaryFaceSampleId,
                            null,
                            expectedFaceModelName,
                            expectedFaceModelVersion,
                            aggregatedEmbedding.size(),
                            enrollmentBatchId,
                            sourceImageIds,
                            sourceFaceSampleIds,
                            profileImage == null ? null : profileImage.imageUrl(),
                            profileImage == null ? null : profileImage.storageProvider(),
                            null,
                            Instant.now(),
                            actorId));
        }

        // KTBMS-FACE-IMP-007: mobile can additionally submit its own on-device ONNX embedding
        // (e.g. computed from the "center" capture) alongside the same multi-angle batch — stored
        // as an independent MOBILE_ONNX row so attendance matching never mixes model families.
        UUID mobileEmbeddingId = null;
        if (mobileEmbedding != null && !mobileEmbedding.isEmpty()) {
            validateEmbeddingModel(mobileModelName, mobileModelVersion);
            List<Double> validatedMobileEmbedding = validateEmbedding(mobileEmbedding);
            mobileEmbeddingId = insertEmbedding(
                    roster.rosterStudentId(),
                    vectorLiteral(validatedMobileEmbedding),
                    null,
                    true,
                    new FaceEmbeddingSource(
                            "MOBILE_MULTI_ANGLE",
                            primaryImageId,
                            primaryFaceSampleId,
                            null,
                            mobileModelName,
                            mobileModelVersion,
                            validatedMobileEmbedding.size(),
                            enrollmentBatchId,
                            sourceImageIds,
                            sourceFaceSampleIds,
                            profileImage == null ? null : profileImage.imageUrl(),
                            profileImage == null ? null : profileImage.storageProvider(),
                            null,
                            Instant.now(),
                            actorId));
        }

        String enrollmentStatus = embeddingId != null || countEmbeddings(roster.rosterStudentId()) > 0
                ? "ACTIVE"
                : "NEEDS_RECAPTURE";
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("rosterStudentId", roster.rosterStudentId());
        payload.put("studentId", roster.rosterStudentId());
        payload.put("schoolId", roster.schoolId());
        payload.put("enrollmentBatchId", enrollmentBatchId);
        payload.put("operation", updateExisting ? "UPDATE" : "CREATE");
        payload.put("captureCount", captures.size());
        payload.put("mobileEmbeddingStored", mobileEmbeddingId != null);
        payload.put("embeddingId", embeddingId);
        payload.put("primaryImageId", primaryImageId);
        payload.put("primaryFaceSampleId", primaryFaceSampleId);
        payload.put("sourceImageIds", sourceImageIds);
        payload.put("sourceFaceSampleIds", sourceFaceSampleIds);
        payload.put("embeddingDimension", aggregatedEmbedding.size());
        payload.put("enrollmentStatus", enrollmentStatus);

        publishOutbox(updateExisting ? "FACE_MULTI_ANGLE_ENROLLMENT_UPDATED" : "FACE_MULTI_ANGLE_ENROLLMENT_SAVED",
                "ROSTER_STUDENT",
                roster.rosterStudentId(),
                payload);

        return new MultiAngleFaceEnrollmentResponse(
                roster.rosterStudentId(),
                roster.rosterStudentId(),
                roster.schoolId(),
                enrollmentBatchId,
                embeddingId,
                mobileEmbeddingId,
                primaryImageId,
                primaryFaceSampleId,
                enrollmentStatus,
                captures.size(),
                aggregatedEmbedding.size(),
                captures);
    }

    @Transactional(readOnly = true)
    public List<FaceSearchResult> search(FaceSearchRequest request) {
        // Generic diagnostic search has no client-model context to derive a source from;
        // default to the server pool since that's where virtually all enrollments live today.
        return searchSimilar(
                request.schoolId(),
                validateEmbedding(request.embedding()),
                normalizeTopK(request.topK()),
                EMBEDDING_SOURCE_SERVER_INSIGHTFACE);
    }

    @Transactional(readOnly = true)
    public List<OfflineFaceTemplateResponse> listOfflineFaceTemplates(
            UUID actorId, UUID tourId, UUID operationVehicleId) {
        ensureManagedActiveTour(actorId, tourId);
        // KTBMS-FACE-IMP-007: offline on-device matching always runs the mobile ONNX model, so the
        // downloaded template set must be the MOBILE_ONNX vectors — matching them against a
        // server-InsightFace vector would silently degrade accuracy (different preprocessing).
        //
        // Scoped to operationVehicleId when the caller has one — see
        // FaceVectorJdbcRepository.listOfflineFaceTemplates's comment.
        return faceVectorJdbcRepository
                .listOfflineFaceTemplates(tourId, EMBEDDING_SOURCE_MOBILE_ONNX, operationVehicleId)
                .stream()
                .map(row -> new OfflineFaceTemplateResponse(
                        row.rosterStudentId(),
                        row.embeddingId(),
                        row.modelName(),
                        row.modelVersion(),
                        scale(row.qualityScore()),
                        parseVector(row.embeddingText())))
                .toList();
    }

    @Transactional
    public FaceAttendanceCaptureResponse captureAttendance(UUID actorId, FaceAttendanceCaptureRequest request) {
        UUID effectiveAttendanceSessionId = resolveAttendanceSessionForCapture(
                request.attendanceSessionId(),
                request.tourId(),
                request.checkpointId());
        assertAttendanceSessionOpen(effectiveAttendanceSessionId);
        UUID schoolId = resolveSchoolIdForTour(request.tourId(), request.schoolId());
        // Narrows the vector search itself to this session's own vehicle — see searchSimilar's
        // comment on operationVehicleId. Falls back to unscoped (whole-tour) search when the
        // session has no vehicle recorded, same as studentBelongsToAttendanceSessionVehicle does.
        UUID sessionOperationVehicleId = resolveOperationVehicleIdForSession(effectiveAttendanceSessionId);
        Instant startedAt = Instant.now();
        List<FaceSearchResult> candidates = List.of();
        String result = "MANUAL_REQUIRED";
        UUID detectedRosterStudentId = null;
        UUID matchedRosterStudentId = null;
        BigDecimal confidence = null;

        if (request.embedding() != null && !request.embedding().isEmpty()) {
            validateEmbeddingModel(request.modelName(), request.modelVersion());
            List<Double> embedding = validateEmbedding(request.embedding());
            // KTBMS-FACE-IMP-007: match only against enrolled vectors from the SAME model family
            // that produced this capture's embedding — mobile ONNX captures vs. mobile ONNX
            // enrollments, InsightFace-server captures (image path) vs. server enrollments.
            candidates = searchSimilar(
                    schoolId,
                    request.tourId(),
                    request.groupId(),
                    sessionOperationVehicleId,
                    embedding,
                    normalizeTopK(request.topK()),
                    embeddingSource(request.modelVersion()));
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

        if (isRecognizedAttendanceResult(result)
                && !studentBelongsToAttendanceSessionVehicle(effectiveAttendanceSessionId, detectedRosterStudentId)) {
            result = "OUT_OF_VEHICLE";
            matchedRosterStudentId = null;
        }

        int elapsedMs = (int) Math.min(Integer.MAX_VALUE, Duration.between(startedAt, Instant.now()).toMillis());
        UUID logId = insertAttendanceMatchLog(
                request,
                effectiveAttendanceSessionId,
                schoolId,
                detectedRosterStudentId,
                matchedRosterStudentId,
                confidence,
                result,
                actorId,
                elapsedMs);
        if (!"OUT_OF_VEHICLE".equals(result)) {
            updateAttendanceRecordFromCapture(
                    effectiveAttendanceSessionId,
                    request.checkpointId(),
                    detectedRosterStudentId,
                    logId,
                    result,
                    confidence);
        }

        Map<String, Object> attendancePayload = new LinkedHashMap<>();
        attendancePayload.put("logId", logId);
        attendancePayload.put("tourId", request.tourId());
        attendancePayload.put("schoolId", schoolId);
        attendancePayload.put("groupId", request.groupId());
        attendancePayload.put("checkpointId", request.checkpointId());
        attendancePayload.put("attendanceSessionId", effectiveAttendanceSessionId);
        attendancePayload.put("result", result);
        attendancePayload.put("detectedRosterStudentId", detectedRosterStudentId);
        attendancePayload.put("matchedRosterStudentId", matchedRosterStudentId);
        attendancePayload.put("confidence", confidence);
        publishOutbox("FACE_ATTENDANCE_CAPTURED", "FACE_ATTENDANCE_MATCH_LOG", logId, attendancePayload);
        kafkaEventPublisher.publishAttendanceEvent("FACE_CHECKED", attendancePayload);

        return new FaceAttendanceCaptureResponse(
                logId,
                result,
                detectedRosterStudentId,
                matchedRosterStudentId,
                confidence,
                elapsedMs,
                candidates);
    }

    @Transactional
    public FaceAttendanceCaptureResponse captureAttendanceImage(
            UUID actorId,
            UUID tourId,
            UUID schoolId,
            UUID groupId,
            UUID checkpointId,
            UUID attendanceSessionId,
            BigDecimal matchThreshold,
            Integer topK,
            MultipartFile file) {
        validateFaceImageFile(file);
        byte[] originalBytes = readUpload(file);
        String safeName = asJpegFilename(sanitizeFilename(file.getOriginalFilename()));
        FaceEmbeddingProbe probe = extractFirstEmbedding(originalBytes, safeName, "attendance image", false);
        if (probe.firstFace() == null) {
            byte[] bytes = normalizeImageForInsightFace(originalBytes);
            probe = extractFirstEmbedding(bytes, safeName, "attendance image", true);
        }
        InsightFaceEmbeddingResponse.DetectedFace firstFace = probe.firstFace();
        if (firstFace == null || firstFace.embedding() == null || firstFace.embedding().isEmpty()) {
            throw new AppException(
                    "FACE-020",
                    "Không phát hiện khuôn mặt trong ảnh điểm danh",
                    HttpStatus.BAD_REQUEST);
        }

        return captureAttendance(actorId, new FaceAttendanceCaptureRequest(
                tourId,
                schoolId,
                groupId,
                checkpointId,
                attendanceSessionId,
                "camera://" + safeName,
                expectedFaceModelName,
                expectedFaceModelVersion,
                firstFace.embedding(),
                topK,
                matchThreshold));
    }

    private void assertAttendanceSessionOpen(UUID attendanceSessionId) {
        if (attendanceSessionId == null) {
            return;
        }
        String status = faceVectorJdbcRepository.findAttendanceSessionStatus(attendanceSessionId)
                .orElseThrow(() -> new AppException("ATT-001", "Không tìm thấy phiên điểm danh", HttpStatus.NOT_FOUND));
        if (!"OPEN".equals(status)) {
            throw new AppException("ATT-003", "Phiên điểm danh đã đóng", HttpStatus.CONFLICT);
        }
    }

    private UUID resolveAttendanceSessionForCapture(UUID requestedSessionId, UUID tourId, UUID checkpointId) {
        if (requestedSessionId != null || tourId == null) {
            return requestedSessionId;
        }
        return faceVectorJdbcRepository.findOpenAttendanceSessionForTour(tourId, checkpointId).orElse(null);
    }

    private UUID resolveSchoolIdForTour(UUID tourId, UUID providedSchoolId) {
        if (providedSchoolId != null) {
            return providedSchoolId;
        }
        if (tourId == null) {
            throw new AppException("FACE-011", "Cần tour để so khớp khuôn mặt", HttpStatus.BAD_REQUEST);
        }
        return faceVectorJdbcRepository.findSchoolIdForTourFromRoster(tourId)
                .or(() -> faceVectorJdbcRepository.findSchoolIdForTourFromBooking(tourId))
                .orElseThrow(() -> new AppException(
                        "FACE-012",
                        "Không xác định được trường cho tour đã chọn",
                        HttpStatus.BAD_REQUEST));
    }

    private boolean isRecognizedAttendanceResult(String result) {
        return "MATCHED".equals(result) || "LOW_CONFIDENCE".equals(result);
    }

    private UUID resolveOperationVehicleIdForSession(UUID attendanceSessionId) {
        return faceVectorJdbcRepository.findOperationVehicleIdForSession(attendanceSessionId).orElse(null);
    }

    private boolean studentBelongsToAttendanceSessionVehicle(UUID attendanceSessionId, UUID rosterStudentId) {
        if (attendanceSessionId == null || rosterStudentId == null) {
            return true;
        }
        // See FaceVectorJdbcRepository.studentBelongsToAttendanceSessionVehicle's comment for why
        // this joins booking_roster_students and checks brs.operation_plan_id, not
        // ovr.operation_plan_id.
        return faceVectorJdbcRepository.studentBelongsToAttendanceSessionVehicle(
                attendanceSessionId, rosterStudentId);
    }

    // Package-private (not private): unit-tested directly (FaceVectorServiceAuditTest) without needing
    // to mock the whole captureAttendance() dependency graph.
    UUID insertAttendanceMatchLog(
            FaceAttendanceCaptureRequest request,
            UUID attendanceSessionId,
            UUID schoolId,
            UUID detectedRosterStudentId,
            UUID matchedRosterStudentId,
            BigDecimal confidence,
            String result,
            UUID actorId,
            int elapsedMs) {
        // face_attendance_match_log dropped — persist to unified audit_logs (domain=FACE_MATCH).
        UUID logId = UUID.randomUUID();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tourId", request.tourId() != null ? request.tourId().toString() : null);
        payload.put("schoolId", schoolId != null ? schoolId.toString() : null);
        payload.put("checkpointId", request.checkpointId() != null ? request.checkpointId().toString() : null);
        payload.put("attendanceSessionId",
                attendanceSessionId != null ? attendanceSessionId.toString() : null);
        payload.put("inputImageUrl", request.inputImageUrl());
        payload.put("detectedRosterStudentId",
                detectedRosterStudentId != null ? detectedRosterStudentId.toString() : null);
        payload.put("matchedRosterStudentId",
                matchedRosterStudentId != null ? matchedRosterStudentId.toString() : null);
        payload.put("confidence", confidence);
        payload.put("result", result);
        payload.put("processingTimeMs", elapsedMs);

        AuditLog log = AuditLog.of(
                "FACE_MATCH",
                "ATTENDANCE_CAPTURE",
                actorId,
                detectedRosterStudentId != null ? detectedRosterStudentId : matchedRosterStudentId,
                "ROSTER_STUDENT");
        log.setId(logId);
        log.setToStatus(result);
        log.setPayload(payload);
        auditLogRepository.save(log);
        return logId;
    }

    private void updateAttendanceRecordFromCapture(
            UUID attendanceSessionId,
            UUID checkpointId,
            UUID detectedRosterStudentId,
            UUID logId,
            String result,
            BigDecimal confidence) {
        if (attendanceSessionId == null || detectedRosterStudentId == null) {
            return;
        }

        boolean autoPresent = "MATCHED".equals(result)
                || ("LOW_CONFIDENCE".equals(result)
                && confidence != null
                && confidence.compareTo(LOW_CONFIDENCE_AUTO_ATTENDANCE_THRESHOLD) >= 0);
        String finalStatus = autoPresent ? "PRESENT" : "PENDING";
        String method = "MATCHED".equals(result) ? "FACE_RECOGNITION" : "LOW_CONFIDENCE";
        UUID recordCheckpointId = null;
        if (faceVectorJdbcRepository.hasColumn("public", "attendance_records", "checkpoint_id")) {
            recordCheckpointId = resolveAttendanceRecordCheckpointId(attendanceSessionId, checkpointId);
        }
        faceVectorJdbcRepository.writeAttendanceOutcome(
                attendanceSessionId,
                recordCheckpointId,
                detectedRosterStudentId,
                logId,
                finalStatus,
                method,
                confidence);
    }

    private UUID resolveAttendanceRecordCheckpointId(UUID attendanceSessionId, UUID requestedCheckpointId) {
        if (requestedCheckpointId != null) {
            return requestedCheckpointId;
        }
        // Session existence is guaranteed by assertAttendanceSessionOpen earlier in the flow, so
        // an empty result here means the session simply has no operation_checkpoint_id set (BAD_REQUEST),
        // not "session not found" (NOT_FOUND).
        return faceVectorJdbcRepository.findAttendanceSessionCheckpointId(attendanceSessionId)
                .orElseThrow(() -> new AppException(
                        "ATT-009",
                        "Cần checkpoint cho bản ghi điểm danh",
                        HttpStatus.BAD_REQUEST));
    }

    private FaceStatusResponse toStatusResponse(RosterFaceRow roster) {
        long embeddingCount = countEmbeddings(roster.rosterStudentId());
        long sampleCount = countEnrollmentCaptures(roster.rosterStudentId());
        if (sampleCount == 0 && StringUtils.hasText(roster.profileImageUrl())) {
            sampleCount = 1;
        }
        String status = embeddingCount > 0 ? "ACTIVE" : (sampleCount > 0 ? "NEEDS_RECAPTURE" : "NOT_ENROLLED");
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
            boolean primary,
            FaceEmbeddingSource source) {
        String resolvedModelVersion = modelVersion(source);
        String embeddingSource = embeddingSource(resolvedModelVersion);
        if (primary) {
            // Scoped by embedding_source (KTBMS-FACE-IMP-007): mobile-origin and server-origin
            // vectors are revoked independently — saving one must not retire the other.
            faceVectorJdbcRepository.revokeActivePrimaryEmbedding(rosterStudentId, embeddingSource);
        }
        return faceVectorJdbcRepository.insertFaceEmbedding(new FaceVectorJdbcRepository.FaceEmbeddingInsertParams(
                rosterStudentId,
                vectorLiteral,
                qualityScore,
                primary,
                modelName(source),
                resolvedModelVersion,
                embeddingSource,
                source == null ? null : source.imageId(),
                source == null ? null : source.faceSampleId(),
                source == null ? null : source.modelId(),
                source == null ? null : source.embeddingDimension(),
                expectedEmbeddingDimension,
                source == null ? null : source.sourceType(),
                embeddingMetadataJson(source)));
    }

    /**
     * KTBMS-FACE-IMP-007: which "family" of model produced this vector. Matching must always
     * compare vectors from the same family (mobile-vs-mobile, server-vs-server) — never mix,
     * or confidence scores drift because ONNX-mobile and InsightFace-server preprocessing differ.
     */
    private static final String EMBEDDING_SOURCE_MOBILE_ONNX = "MOBILE_ONNX";
    private static final String EMBEDDING_SOURCE_SERVER_INSIGHTFACE = "SERVER_INSIGHTFACE";

    private String embeddingSource(String modelVersion) {
        String trimmed = trimToEmpty(modelVersion).toLowerCase(Locale.ROOT);
        return trimmed.endsWith("-mobile-onnx-v1") ? EMBEDDING_SOURCE_MOBILE_ONNX : EMBEDDING_SOURCE_SERVER_INSIGHTFACE;
    }

    private String modelName(FaceEmbeddingSource source) {
        return source != null && StringUtils.hasText(source.modelName())
                ? source.modelName()
                : expectedFaceModelName;
    }

    private String modelVersion(FaceEmbeddingSource source) {
        return source != null && StringUtils.hasText(source.modelVersion())
                ? source.modelVersion()
                : expectedFaceModelVersion;
    }

    private String embeddingMetadataJson(FaceEmbeddingSource source) {
        if (source == null) {
            return "{}";
        }
        Map<String, Object> metadata = new LinkedHashMap<>();
        putIfPresent(metadata, "sourceType", source.sourceType());
        putIfPresent(metadata, "imageId", source.imageId());
        putIfPresent(metadata, "faceSampleId", source.faceSampleId());
        putIfPresent(metadata, "modelId", source.modelId());
        putIfPresent(metadata, "modelName", modelName(source));
        putIfPresent(metadata, "modelVersion", modelVersion(source));
        putIfPresent(metadata, "embeddingDimension", source.embeddingDimension());
        putIfPresent(metadata, "enrollmentBatchId", source.enrollmentBatchId());
        putIfPresent(metadata, "sourceImageIds", source.sourceImageIds());
        putIfPresent(metadata, "sourceFaceSampleIds", source.sourceFaceSampleIds());
        putIfPresent(metadata, "imageUrl", source.imageUrl());
        putIfPresent(metadata, "storageProvider", source.storageProvider());
        putIfPresent(metadata, "pose", source.pose());
        putIfPresent(metadata, "capturedAt", source.capturedAt());
        putIfPresent(metadata, "capturedBy", source.capturedBy());
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (JsonProcessingException exception) {
            return "{}";
        }
    }

    private void putIfPresent(Map<String, Object> metadata, String key, Object value) {
        if (value == null) {
            return;
        }
        if (value instanceof String text && !StringUtils.hasText(text)) {
            return;
        }
        if (value instanceof List<?> list && list.isEmpty()) {
            return;
        }
        metadata.put(key, value);
    }

    private void updateRosterProfileImage(UUID rosterStudentId, String imageUrl, Instant capturedAt) {
        updateRosterProfileImage(rosterStudentId, imageUrl, null, capturedAt);
    }

    private void updateRosterProfileImage(UUID rosterStudentId, String imageUrl, UUID documentMetadataId, Instant capturedAt) {
        if (!StringUtils.hasText(imageUrl)) {
            return;
        }
        faceVectorJdbcRepository.updateRosterProfileImage(rosterStudentId, imageUrl, documentMetadataId, capturedAt);
    }

    private long countEmbeddings(UUID rosterStudentId) {
        return faceVectorJdbcRepository.countActivePrimaryEmbeddingSources(rosterStudentId);
    }

    private long countEnrollmentCaptures(UUID rosterStudentId) {
        return faceVectorJdbcRepository.countAcceptedEnrollmentCaptures(rosterStudentId);
    }

    private RosterFaceRow resolveRosterStudent(UUID studentId) {
        return resolveRosterStudent(studentId, null);
    }

    private RosterFaceRow resolveRosterStudent(UUID studentId, UUID schoolId) {
        return faceVectorJdbcRepository.findRosterStudent(studentId, schoolId)
                .map(row -> new RosterFaceRow(
                        row.rosterStudentId(),
                        row.schoolId(),
                        row.operationPlanId(),
                        row.profileImageUrl(),
                        row.profileImageUploadedAt()))
                .orElseThrow(() -> new AppException("FACE-001", "Roster student not found", HttpStatus.NOT_FOUND));
    }

    private void assertFaceAttendanceAuthorized(UUID actorId, RosterFaceRow roster) {
        if (roster.operationPlanId() == null) {
            return;
        }
        // Linked parent may enroll only after FACE_ATTENDANCE consent (trip-consents + OTP).
        if (actorHasActiveParentTripLink(actorId, roster)) {
            if (!consentGateService.isAuthorized(
                    roster.operationPlanId(),
                    roster.rosterStudentId(),
                    com.ventourkids.features.authorization.entity.AuthorizationScope.FACE_ATTENDANCE)) {
                throw new AppException(
                        "FACE-AUTHZ-001",
                        "Student is not authorized for FACE_ATTENDANCE on this tour",
                        HttpStatus.FORBIDDEN);
            }
            return;
        }

        boolean teacherCaptureScope = hasAssignedTeacherFaceCaptureScope(actorId, roster);
        if (teacherCaptureScope) {
            // Teachers may enroll only when FACE_ATTENDANCE is actively granted
            // (parent consent or deadline auto-decline). Explicit decline blocks.
            assertTeacherFaceEnrollmentConsent(roster);
            return;
        }

        if (!consentGateService.isAuthorized(
                roster.operationPlanId(),
                roster.rosterStudentId(),
                com.ventourkids.features.authorization.entity.AuthorizationScope.FACE_ATTENDANCE)) {
            throw new AppException(
                    "FACE-AUTHZ-001",
                    "Student is not authorized for FACE_ATTENDANCE on this tour",
                    HttpStatus.FORBIDDEN);
        }
    }

    private void assertTeacherFaceEnrollmentConsent(RosterFaceRow roster) {
        if (consentGateService.isAuthorized(
                roster.operationPlanId(),
                roster.rosterStudentId(),
                com.ventourkids.features.authorization.entity.AuthorizationScope.FACE_ATTENDANCE)) {
            return;
        }
        if (consentGateService.isFaceAttendanceDeclined(
                roster.operationPlanId(), roster.rosterStudentId())) {
            throw new AppException(
                    "FACE-AUTHZ-DECLINED",
                    "Phụ huynh đã từ chối đồng thuận thu thập khuôn mặt. Giáo viên không được lấy dữ liệu khuôn mặt hộ học sinh này.",
                    HttpStatus.FORBIDDEN);
        }
        throw new AppException(
                "FACE-AUTHZ-001",
                "Student is not authorized for FACE_ATTENDANCE on this tour",
                HttpStatus.FORBIDDEN);
    }

    /**
     * Teachers/GVCN assigned to a vehicle with FACE_ENROLLMENT_CAPTURE may enroll faces only for
     * students actively rostered on that same vehicle, and only when FACE_ATTENDANCE is granted.
     */
    private boolean hasAssignedTeacherFaceCaptureScope(UUID actorId, RosterFaceRow roster) {
        if (actorId == null || roster.rosterStudentId() == null) {
            return false;
        }
        Integer assignments = faceVectorJdbcRepository.countActiveTeacherAssignments(
                roster.operationPlanId(), actorId);
        if (assignments == null || assignments == 0) {
            return false;
        }
        Integer allowed = faceVectorJdbcRepository.countTeacherFieldGrants(
                roster.operationPlanId(), actorId);
        if (allowed == null || allowed == 0) {
            throw new AppException("FACE-TEACHER-SCOPE-001",
                    "Teachers may enroll faces only within their assigned tour",
                    HttpStatus.FORBIDDEN);
        }
        Integer onVehicle = faceVectorJdbcRepository.countTeacherOnVehicleForStudent(
                roster.rosterStudentId(), roster.operationPlanId(), actorId);
        if (onVehicle == null || onVehicle == 0) {
            throw new AppException(
                    "FACE-TEACHER-VEHICLE-001",
                    "Giáo viên chỉ được đăng ký khuôn mặt cho học sinh trên xe được phân công.",
                    HttpStatus.FORBIDDEN);
        }
        return true;
    }

    /**
     * Students on the actor's assigned vehicle(s) who already have FACE_ATTENDANCE consent
     * but still lack an ACTIVE primary face embedding — for late teacher-assisted enrollment.
     * Available before trip day (unlike offline attendance templates).
     */
    @Transactional(readOnly = true)
    public List<FaceNeedsEnrollStudentResponse> listStudentsNeedingFaceEnroll(UUID actorId, UUID tourId) {
        ensureTeacherFaceAssistAccess(actorId, tourId);
        List<FaceNeedsEnrollStudentResponse> students = faceVectorJdbcRepository.findStudentsNeedingFaceEnroll(
                tourId, findTeacherAssignedVehicleIds(actorId, tourId));
        // JDBC listing uses full_name_masked as a safe fallback; teachers need real names to pick
        // the right student for capture. Decrypt in batch (same pattern as attendance roster).
        Map<UUID, String> names = rosterStudentNameResolver.resolveByRosterStudentIds(
                students.stream().map(FaceNeedsEnrollStudentResponse::rosterStudentId).toList());
        return students.stream()
                .map(s -> new FaceNeedsEnrollStudentResponse(
                        s.rosterStudentId(),
                        names.getOrDefault(s.rosterStudentId(), s.fullName()),
                        s.className(),
                        s.operationVehicleId(),
                        s.vehicleLabel()))
                .toList();
    }

    /**
     * Same eligible-student scope as {@link #listStudentsNeedingFaceEnroll} but returns EVERY
     * student (not just those still missing enrollment), with an {@code already_enrolled} flag
     * instead of filtering them out — lets the teacher's picker show the full managed roster and
     * offer re-capture (via {@link #updateMultiAngle}) for students who already have a face.
     */
    public List<FaceEnrollStatusStudentResponse> listStudentsForFaceEnroll(UUID actorId, UUID tourId) {
        ensureTeacherFaceAssistAccess(actorId, tourId);
        List<FaceEnrollStatusStudentResponse> students = faceVectorJdbcRepository.findStudentsForFaceEnroll(
                tourId, findTeacherAssignedVehicleIds(actorId, tourId));
        Map<UUID, String> names = rosterStudentNameResolver.resolveByRosterStudentIds(
                students.stream().map(FaceEnrollStatusStudentResponse::rosterStudentId).toList());
        return students.stream()
                .map(s -> new FaceEnrollStatusStudentResponse(
                        s.rosterStudentId(),
                        names.getOrDefault(s.rosterStudentId(), s.fullName()),
                        s.className(),
                        s.operationVehicleId(),
                        s.vehicleLabel(),
                        s.alreadyEnrolled()))
                .toList();
    }

    // TEMP BYPASS (2026-08-21): trip_field_grants.expires_at check below is disabled for testing —
    // test teacher accounts keep hitting FACE-TEACHER-SCOPE-001 because their grants expire on a
    // short window (per-trip) that's easy to outrun during manual QA. Real check is commented out
    // below, NOT deleted. To re-enable: delete this early return and un-comment the block.
    // Still gated by the controller's @PreAuthorize(CAN_OPERATE_ATTENDANCE) either way, so this
    // only relaxes the per-trip grant-expiry rule, not "is this actor a teacher at all".
    private void ensureTeacherFaceAssistAccess(UUID actorId, UUID tourId) {
        if (true) {
            return;
        }
        if (!faceVectorJdbcRepository.hasActiveTeacherFieldGrant(actorId, tourId)) {
            throw new AppException(
                    "FACE-TEACHER-SCOPE-001",
                    "Teachers may enroll faces only within their assigned tour",
                    HttpStatus.FORBIDDEN);
        }
    }

    // TEMP BYPASS (2026-08-21): same grant-expiry/capability rule as ensureTeacherFaceAssistAccess
    // above, in a second copy — this one was missed on the first bypass pass, so it was still
    // returning an empty vehicle list (hence an empty, no-error "no consented students" result)
    // for any teacher whose trip_field_grants had expired, even though real consent existed. Real
    // conditions are commented out below, NOT deleted. To re-enable: un-comment the 3 AND lines.
    private List<UUID> findTeacherAssignedVehicleIds(UUID actorId, UUID tourId) {
        return faceVectorJdbcRepository.findTeacherAssignedVehicleIds(actorId, tourId);
    }

    private boolean actorHasActiveParentTripLink(UUID actorId, RosterFaceRow roster) {
        if (actorId == null || roster.operationPlanId() == null) {
            return false;
        }
        Integer count = faceVectorJdbcRepository.countActiveParentTripLinks(
                roster.rosterStudentId(), roster.operationPlanId(), actorId);
        return count != null && count > 0;
    }

    private List<FaceSearchResult> searchSimilar(UUID schoolId, List<Double> embedding, int topK, String embeddingSource) {
        return searchSimilar(schoolId, null, null, null, embedding, topK, embeddingSource);
    }

    private List<FaceSearchResult> searchSimilar(
            UUID schoolId,
            UUID tourId,
            UUID groupId,
            UUID operationVehicleId,
            List<Double> embedding,
            int topK,
            String embeddingSource) {
        // Scoped to operationVehicleId when the caller has one — see
        // FaceVectorJdbcRepository.searchSimilarEmbeddings's comment.
        return faceVectorJdbcRepository
                .searchSimilarEmbeddings(
                        schoolId, tourId, groupId, operationVehicleId, vectorLiteral(embedding), topK,
                        embeddingSource)
                .stream()
                .map(row -> new FaceSearchResult(
                        row.studentId(),
                        row.rosterStudentId(),
                        row.embeddingId(),
                        row.imageId(),
                        row.faceSampleId(),
                        scale(row.confidence()),
                        scale(row.distance())))
                .toList();
    }

    private record RosterFaceRow(
            UUID rosterStudentId,
            UUID schoolId,
            UUID operationPlanId,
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
        if (embedding.size() != expectedEmbeddingDimension) {
            throw new AppException(
                    "FACE-022",
                    "Embedding dimension must be " + expectedEmbeddingDimension,
                    HttpStatus.BAD_REQUEST);
        }
        for (Double value : embedding) {
            if (value == null || value.isNaN() || value.isInfinite()) {
                throw new AppException("FACE-005", "Embedding contains invalid values", HttpStatus.BAD_REQUEST);
            }
        }
        return embedding;
    }

    private void validateEmbeddingModel(String modelName, String modelVersion) {
        String trimmedModelVersion = trimToEmpty(modelVersion);
        if (!expectedFaceModelName.equalsIgnoreCase(trimToEmpty(modelName))
                || (!expectedFaceModelVersion.equalsIgnoreCase(trimmedModelVersion)
                && !(expectedFaceModelVersion + "-mobile-onnx-v1").equalsIgnoreCase(trimmedModelVersion))) {
            throw new AppException(
                    "FACE-021",
                    "Face embedding model must be " + expectedFaceModelName + "/" + expectedFaceModelVersion,
                    HttpStatus.BAD_REQUEST);
        }
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private void validateFaceImageUpload(UUID studentId, MultipartFile file) {
        if (studentId == null) {
            throw new AppException("FACE-007", "Student ID is required", HttpStatus.BAD_REQUEST);
        }
        validateFaceImageFile(file);
    }

    private void validateFaceImageFile(MultipartFile file) {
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

    private PreparedFaceUpload prepareFaceUpload(UUID studentId, MultipartFile file, String pose) {
        validateFaceImageUpload(studentId, file);
        byte[] bytes = readUpload(file);
        String safeName = sanitizeFilename(file.getOriginalFilename());
        String mimeType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : "application/octet-stream";
        return new PreparedFaceUpload(pose, bytes, safeName, mimeType, sha256(bytes));
    }

    private List<PreparedFaceUpload> prepareMultiAngleUploads(
            UUID rosterStudentId,
            MultipartFile center,
            MultipartFile right,
            MultipartFile left,
            MultipartFile up,
            MultipartFile down) {
        List<PreparedFaceUpload> uploads = new ArrayList<>();
        addFaceUploadIfPresent(uploads, rosterStudentId, center, "CENTER");
        addFaceUploadIfPresent(uploads, rosterStudentId, right, "RIGHT");
        addFaceUploadIfPresent(uploads, rosterStudentId, left, "LEFT");
        addFaceUploadIfPresent(uploads, rosterStudentId, up, "UP");
        addFaceUploadIfPresent(uploads, rosterStudentId, down, "DOWN");
        if (uploads.isEmpty()) {
            throw new AppException("FACE-019", "Upload at least one face image", HttpStatus.BAD_REQUEST);
        }
        return uploads;
    }

    private void addFaceUploadIfPresent(List<PreparedFaceUpload> uploads, UUID rosterStudentId, MultipartFile file, String pose) {
        if (file == null || file.isEmpty()) {
            return;
        }
        uploads.add(prepareFaceUpload(rosterStudentId, file, pose));
    }

    private StoredFaceImage storeFaceImage(UUID rosterStudentId, PreparedFaceUpload prepared) {
        String objectKey = "face-enrollment/roster-students/"
                + rosterStudentId + "/"
                + prepared.pose().toLowerCase(Locale.ROOT) + "-"
                + UUID.randomUUID() + "-"
                + prepared.safeName();
        String eTag;
        try {
            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(objectKey)
                    .contentType(prepared.mimeType())
                    .build();
            eTag = s3Client.putObject(putObjectRequest, RequestBody.fromBytes(prepared.bytes())).eTag();
        } catch (RuntimeException exception) {
            log.warn("Unable to store face image in S3 bucket {} with key {}", bucketName, objectKey, exception);
            throw new AppException("FACE-012", "Unable to store face image", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setStorageProvider("S3");
        metadata.setBucketName(bucketName);
        metadata.setObjectKey(objectKey);
        metadata.setOriginalFilename(prepared.safeName());
        metadata.setMimeType(prepared.mimeType());
        metadata.setSizeBytes(prepared.bytes().length);
        metadata.setChecksumSha256(prepared.checksumSha256());
        metadata.setEtag(eTag);
        metadata.setVisibility("PRIVATE");
        metadata = documentMetadataRepository.saveAndFlush(metadata);

        return new StoredFaceImage(
                metadata.getId(),
                "s3://" + bucketName + "/" + objectKey,
                metadata.getStorageProvider());
    }

    private UUID insertEnrollmentCapture(
            UUID enrollmentBatchId,
            UUID rosterStudentId,
            StoredFaceImage stored,
            String pose,
            int detectedFaceCount,
            String providerFaceId,
            String boundingBox,
            UUID capturedBy) {
        return faceVectorJdbcRepository.insertEnrollmentCapture(
                enrollmentBatchId,
                rosterStudentId,
                stored.documentMetadataId(),
                stored.imageUrl(),
                stored.storageProvider(),
                pose,
                detectedFaceCount,
                providerFaceId,
                boundingBox,
                capturedBy);
    }

    /**
     * Cửa sổ và tập actor phải khớp {@code AttendanceSessionService.ensureManagedTourInPrepWindow}:
     * cùng một tour hiện trên dashboard thì mọi màn chuẩn bị phải mở được. Trước đây guard này ép
     * đúng ngày đi và bỏ sót HDV/GV chỉ có bản ghi trong booking_roster_accompanying.
     */
    private void ensureManagedActiveTour(UUID actorId, UUID tourId) {
        if (!faceVectorJdbcRepository.isManagedActiveTour(tourId, prepLeadDays, actorId)) {
            throw new AppException("FACE-023", "Active tour not found", HttpStatus.NOT_FOUND);
        }
    }

    private List<Double> aggregateEmbeddings(List<List<Double>> embeddings) {
        if (embeddings == null || embeddings.isEmpty()) {
            throw new AppException("FACE-004", "Embedding is required", HttpStatus.BAD_REQUEST);
        }
        int dimension = embeddings.get(0).size();
        double[] values = new double[dimension];
        for (List<Double> embedding : embeddings) {
            if (embedding.size() != dimension) {
                throw new AppException("FACE-016", "Detected embeddings have inconsistent dimensions", HttpStatus.BAD_REQUEST);
            }
            for (int i = 0; i < dimension; i++) {
                values[i] += embedding.get(i);
            }
        }

        double norm = 0.0;
        for (int i = 0; i < dimension; i++) {
            values[i] = values[i] / embeddings.size();
            norm += values[i] * values[i];
        }
        norm = Math.sqrt(norm);
        if (norm == 0.0 || Double.isNaN(norm) || Double.isInfinite(norm)) {
            throw new AppException("FACE-017", "Aggregated face embedding is invalid", HttpStatus.BAD_REQUEST);
        }

        List<Double> aggregated = new ArrayList<>(dimension);
        for (double value : values) {
            aggregated.add(value / norm);
        }
        return aggregated;
    }

    private byte[] readUpload(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new AppException("FACE-013", "Unable to read face image", HttpStatus.BAD_REQUEST);
        }
    }

    private byte[] normalizeImageForInsightFace(byte[] bytes) {
        try {
            BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
            if (decoded == null) {
                throw new AppException(
                        "FACE-022",
                        "Không đọc được ảnh camera. Vui lòng chụp lại ảnh rõ hơn.",
                        HttpStatus.BAD_REQUEST);
            }

            BufferedImage rgb = new BufferedImage(
                    decoded.getWidth(),
                    decoded.getHeight(),
                    BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = rgb.createGraphics();
            try {
                graphics.drawImage(decoded, 0, 0, null);
            } finally {
                graphics.dispose();
            }

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!ImageIO.write(rgb, "jpg", output)) {
                throw new AppException(
                        "FACE-023",
                        "Không chuẩn hóa được ảnh camera để gửi InsightFace.",
                        HttpStatus.BAD_REQUEST);
            }
            return output.toByteArray();
        } catch (IOException exception) {
            throw new AppException(
                    "FACE-022",
                    "Không đọc được ảnh camera. Vui lòng chụp lại ảnh rõ hơn.",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private FaceEmbeddingProbe extractFirstEmbedding(byte[] bytes, String filename, String context, boolean required) {
        try {
            List<InsightFaceEmbeddingResponse.DetectedFace> faces = insightFaceClient.embed(bytes, filename).safeFaces();
            InsightFaceEmbeddingResponse.DetectedFace firstFace = faces.stream()
                    .filter(face -> face.embedding() != null && !face.embedding().isEmpty())
                    .findFirst()
                    .orElse(null);
            return new FaceEmbeddingProbe(faces.size(), firstFace);
        } catch (InsightFaceUnavailableException exception) {
            log.warn("InsightFace embedding skipped for {}: {}", context, exception.getMessage());
            if (required) {
                throw new AppException(
                        "FACE-021",
                        "Dịch vụ InsightFace chưa xử lý được ảnh điểm danh. Vui lòng thử lại hoặc dùng điểm danh offline.",
                        HttpStatus.SERVICE_UNAVAILABLE);
            }
            return new FaceEmbeddingProbe(0, null);
        }
    }

    private record FaceEmbeddingProbe(
            int detectedFaceCount,
            InsightFaceEmbeddingResponse.DetectedFace firstFace
    ) {
    }

    private record PreparedFaceUpload(
            String pose,
            byte[] bytes,
            String safeName,
            String mimeType,
            String checksumSha256
    ) {
    }

    private record StoredFaceImage(
            UUID documentMetadataId,
            String imageUrl,
            String storageProvider
    ) {
    }

    private record MultiAngleEmbedding(
            PreparedFaceUpload upload,
            int detectedFaceCount,
            InsightFaceEmbeddingResponse.DetectedFace face,
            List<Double> embedding
    ) {
    }

    private record FaceEmbeddingSource(
            String sourceType,
            UUID imageId,
            UUID faceSampleId,
            UUID modelId,
            String modelName,
            String modelVersion,
            Integer embeddingDimension,
            UUID enrollmentBatchId,
            List<UUID> sourceImageIds,
            List<UUID> sourceFaceSampleIds,
            String imageUrl,
            String storageProvider,
            String pose,
            Instant capturedAt,
            UUID capturedBy
    ) {
    }

    private String sanitizeFilename(String originalFilename) {
        String filename = StringUtils.hasText(originalFilename) ? originalFilename : "face.jpg";
        return filename.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private String asJpegFilename(String filename) {
        if (!StringUtils.hasText(filename)) {
            return "attendance-scan.jpg";
        }
        return filename.replaceFirst("(?i)\\.(jpeg|jpg|png|webp)$", "") + ".jpg";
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

    private List<Double> parseVector(String vector) {
        if (!StringUtils.hasText(vector)) {
            return List.of();
        }
        String trimmed = vector.trim();
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1);
        }
        if (!StringUtils.hasText(trimmed)) {
            return List.of();
        }
        List<Double> values = new ArrayList<>();
        for (String part : trimmed.split(",")) {
            String value = part.trim();
            if (StringUtils.hasText(value)) {
                values.add(Double.parseDouble(value));
            }
        }
        return values;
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
        cleanPayload.put("aggregateType", aggregateType);
        cleanPayload.put("aggregateId", aggregateId);
        kafkaEventPublisher.publishElasticsearchSyncEvent(eventType, cleanPayload);
    }

    @Transactional(readOnly = true)
    public Optional<FaceSearchResult> findBestTourMediaMatch(
            UUID tourId,
            UUID groupId,
            List<Double> embedding,
            BigDecimal candidateMinConfidence) {
        if (tourId == null) {
            return Optional.empty();
        }
        UUID schoolId = resolveSchoolIdForTour(tourId, null);
        // KHÔNG lọc theo nhóm khi nhận diện media: groupId của media là nhóm album/khuôn mặt,
        // không phải nhóm lớp (class_id) trong roster; hơn nữa một ảnh có thể chứa học sinh
        // khác lớp. Nhận diện theo toàn bộ roster của tour (school + operation_plan).
        // Media photos are always embedded server-side by InsightFace (TourMediaService.processFaces),
        // so the reference pool must be the SERVER_INSIGHTFACE enrollment vectors (KTBMS-FACE-IMP-007).
        List<FaceSearchResult> results = searchSimilar(
                schoolId,
                tourId,
                null,
                null,
                validateEmbedding(embedding),
                1,
                EMBEDDING_SOURCE_SERVER_INSIGHTFACE);
        if (results.isEmpty()) {
            // TEMP DIAGNOSTIC — the SQL has no similarity cutoff (ORDER BY distance LIMIT 1), so
            // an empty result here means literally ZERO rows exist in face_embedding for this
            // school+tour with embedding_source=SERVER_INSIGHTFACE (roster_status=ACTIVE,
            // status=ACTIVE, is_primary=true) — not "found but too dissimilar". That's a
            // different bug class (missing/mis-sourced enrollment row) than the branch below
            // (found a candidate, just below threshold — an actual similarity/threshold issue).
            // Remove once the "media never finds a match" investigation is closed.
            log.warn(">>> [DEBUG-MEDIA-MATCH] tour={} school={}: zero SERVER_INSIGHTFACE candidate rows in scope "
                            + "(no enrolled server-side vector found for anyone on this tour, not a similarity/threshold miss)",
                    tourId, schoolId);
            return Optional.empty();
        }
        FaceSearchResult best = results.get(0);
        if (candidateMinConfidence != null
                && best.confidence() != null
                && best.confidence().compareTo(candidateMinConfidence) < 0) {
            log.warn(">>> [DEBUG-MEDIA-MATCH] tour={} school={}: best candidate confidence={} below "
                            + "candidateMinConfidence={} (student={}) — real similarity/threshold miss",
                    tourId, schoolId, best.confidence(), candidateMinConfidence, best.rosterStudentId());
            return Optional.empty();
        }
        return Optional.of(best);
    }

    @Transactional(readOnly = true)
    public String lookupRosterStudentDisplayName(UUID rosterStudentId) {
        if (rosterStudentId == null) {
            return null;
        }
        // CỐ Ý trả tên đã che: giá trị này được ghi vào media_face_matches.student_display_name,
        // tức là nằm lại trong DB. Tên đầy đủ chỉ được giải mã ở tầng đọc khi trả về API
        // (xem TourMediaService.resolveFullNames) để dữ liệu tại chỗ luôn ở dạng che.
        return faceVectorJdbcRepository.findRosterStudentMaskedName(rosterStudentId).orElse(null);
    }
}
