package com.ventourkids.features.media.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.dto.InsightFaceEmbeddingResponse;
import com.ventourkids.features.media.dto.MediaCommentRequest;
import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.dto.MediaTimelineFilter;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.dto.ModerateMediaRequest;
import com.ventourkids.features.media.dto.PolicyMediaActionRequest;
import com.ventourkids.features.media.dto.UpdateMediaRequest;
import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.features.media.entity.FaceMatchStatus;
import com.ventourkids.features.media.entity.MediaFaceMatch;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;
import com.ventourkids.features.media.entity.TourMedia;
import com.ventourkids.features.media.event.MediaEventPayload;
import com.ventourkids.features.media.mapper.TourMediaMapper;
import com.ventourkids.features.media.repository.MediaFaceMatchRepository;
import com.ventourkids.features.media.repository.TourMediaRepository;
import com.ventourkids.features.notification.entity.NotificationCategory;
import com.ventourkids.features.notification.entity.NotificationPriority;
import com.ventourkids.features.notification.entity.NotificationType;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.features.facevector.dto.FaceSearchResult;
import com.ventourkids.features.facevector.service.FaceVectorService;
import com.ventourkids.integration.insightface.InsightFaceImageNormalizer;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class TourMediaService {
    private static final Logger log = LoggerFactory.getLogger(TourMediaService.class);
    private static final Set<String> IMAGE_MIME_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final Set<String> VIDEO_MIME_TYPES = Set.of("video/mp4", "video/quicktime", "video/webm");
    private static final long MAX_UPLOAD_SIZE_BYTES = 10L * 1024L * 1024L;
    private static final String TOUR_MEDIA_PREFIX = "tour-media/";
    private static final UUID ZERO_UUID = new UUID(0L, 0L);
    private static final String FACE_PROCESSING_SCOPE_MESSAGE =
            "InsightFace only processes images stored under tour-media/";

    private final TourMediaRepository tourMediaRepository;
    private final MediaFaceMatchRepository mediaFaceMatchRepository;
    private final AuditLogRepository auditLogRepository;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final MediaStorageService mediaStorageService;
    private final InsightFaceClient insightFaceClient;
    private final FaceVectorService faceVectorService;
    private final MediaAccessPolicyService accessPolicyService;
    private final TourMediaMapper mapper;
    private final BigDecimal matchThreshold;
    private final BigDecimal candidateThreshold;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final MediaMetrics mediaMetrics;
    private final JdbcTemplate jdbcTemplate;
    private final NotificationService notificationService;
    private final boolean kafkaEnabled;
    private final boolean inlineFaceProcessingFallback;
    private final com.ventourkids.common.identity.AccountDisplayNameResolver accountDisplayNameResolver;
    private final com.ventourkids.features.roster.service.RosterStudentNameResolver rosterStudentNameResolver;
    private final LivestreamVodVisibilityChecker livestreamVodVisibilityChecker;
    private volatile Boolean tourMediaHasGroupIdColumn;

    public TourMediaService(
            TourMediaRepository tourMediaRepository,
            MediaFaceMatchRepository mediaFaceMatchRepository,
            AuditLogRepository auditLogRepository,
            DocumentMetadataRepository documentMetadataRepository,
            MediaStorageService mediaStorageService,
            InsightFaceClient insightFaceClient,
            FaceVectorService faceVectorService,
            MediaAccessPolicyService accessPolicyService,
            TourMediaMapper mapper,
            @Value("${media.insightface.match-threshold:0.55}") BigDecimal matchThreshold,
            @Value("${media.insightface.candidate-threshold:0.45}") BigDecimal candidateThreshold,
            KafkaEventPublisher kafkaEventPublisher,
            MediaMetrics mediaMetrics,
            JdbcTemplate jdbcTemplate,
            NotificationService notificationService,
            @Value("${ventourkids.kafka.enabled:false}") boolean kafkaEnabled,
            @Value("${media.insightface.inline-processing-fallback:true}") boolean inlineFaceProcessingFallback,
            com.ventourkids.common.identity.AccountDisplayNameResolver accountDisplayNameResolver,
            com.ventourkids.features.roster.service.RosterStudentNameResolver rosterStudentNameResolver,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            LivestreamVodVisibilityChecker livestreamVodVisibilityChecker) {
        this.rosterStudentNameResolver = rosterStudentNameResolver;
        this.accountDisplayNameResolver = accountDisplayNameResolver;
        this.livestreamVodVisibilityChecker = livestreamVodVisibilityChecker;
        this.tourMediaRepository = tourMediaRepository;
        this.mediaFaceMatchRepository = mediaFaceMatchRepository;
        this.auditLogRepository = auditLogRepository;
        this.documentMetadataRepository = documentMetadataRepository;
        this.mediaStorageService = mediaStorageService;
        this.insightFaceClient = insightFaceClient;
        this.faceVectorService = faceVectorService;
        this.accessPolicyService = accessPolicyService;
        this.mapper = mapper;
        this.matchThreshold = matchThreshold;
        this.candidateThreshold = candidateThreshold;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.mediaMetrics = mediaMetrics;
        this.jdbcTemplate = jdbcTemplate;
        this.notificationService = notificationService;
        this.kafkaEnabled = kafkaEnabled;
        this.inlineFaceProcessingFallback = inlineFaceProcessingFallback;
    }

    @Transactional
    public MediaUploadResponse uploadAsAccompanyingParent(
            UUID actorId,
            String actorRole,
            UUID tourId,
            UUID activityId,
            UUID checkpointId,
            UUID groupId,
            String caption,
            MultipartFile file) {
        return uploadAsAccompanyingParent(
                actorId,
                actorRole,
                Set.of("MEDIA_UPLOAD"),
                tourId,
                activityId,
                checkpointId,
                groupId,
                caption,
                file);
    }

    @Transactional
    public MediaUploadResponse uploadAsAccompanyingParent(
            UUID actorId,
            String actorRole,
            Set<String> authorities,
            UUID tourId,
            UUID activityId,
            UUID checkpointId,
            UUID groupId,
            String caption,
            MultipartFile file) {
        accessPolicyService.assertCanUploadAsAccompanyingParent(actorId, actorRole, authorities, tourId);
        assertValidOperationPlan(tourId);
        validateUpload(file);
        validateCaption(caption);

        byte[] bytes = readFile(file);
        MediaType mediaType = resolveMediaType(resolveContentType(file));
        String uploadFilename = file.getOriginalFilename();
        String uploadContentType = resolveContentType(file);
        if (mediaType == MediaType.IMAGE) {
            byte[] normalizedBytes = prepareImageBytesForInsightFace(bytes);
            if (normalizedBytes != null && normalizedBytes.length > 0) {
                bytes = normalizedBytes;
                uploadFilename = insightFaceFilename(uploadFilename);
                uploadContentType = "image/jpeg";
            }
        }
        DocumentMetadata metadata = mediaStorageService.uploadTourMedia(
                bytes,
                uploadFilename,
                uploadContentType,
                tourId);

        TourMedia media = new TourMedia();
        media.setTourId(tourId);
        media.setActivityId(activityId);
        media.setCheckpointId(checkpointId);
        media.setGroupId(groupId);
        media.setUploaderAccountId(actorId);
        media.setUploaderRole(StringUtils.hasText(actorRole) ? actorRole : "PARENT");
        media.setDocumentMetadataId(metadata.getId());
        media.setMediaType(mediaType);
        // Không còn bước duyệt trước khi hiển thị: media lên là thấy ngay.
        // Kiểm duyệt chuyển sang hậu kiểm — hide/delete-by-policy vẫn gỡ được sau đó.
        media.setStatus(MediaStatus.APPROVED);
        media.setCaption(caption);
        media.setFaceProcessingStatus(mediaType == MediaType.IMAGE
                ? FaceProcessingStatus.PROCESSING
                : FaceProcessingStatus.NOT_REQUIRED);
        media = tourMediaRepository.save(media);

        recordAudit(media.getId(), actorId, "UPLOAD", "Uploaded media for tour " + tourId);

        // Media hiển thị ngay nên phải vào chỉ mục tìm kiếm ngay; video không qua
        // face processing nên nếu chỉ dựa vào bước đó thì video sẽ không bao giờ được index.
        publishSearchOutbox("MEDIA_APPROVED", media);

        publishMediaEvent("MEDIA_UPLOADED",
                MediaEventPayload.builder()
                        .mediaId(media.getId())
                        .tourId(tourId)
                        .uploaderAccountId(actorId)
                        .mediaType(mediaType.name())
                        .status(media.getStatus().name())
                        .faceProcessingStatus(media.getFaceProcessingStatus().name())
                        .detectedFaceCount(0)
                        .build());

        if (shouldProcessImageInline(mediaType)) {
            processUploadedMediaFaces(media.getId());
            media = findMedia(media.getId());
        }

        List<MediaFaceMatch> matches = findFaceMatches(media.getId());

        // --- Prometheus: upload counter ---
        mediaMetrics.incrementUpload(mediaType.name());

        return mapper.toUploadResponse(media, matches);
    }

    /**
     * Đưa bản ghi livestream lên timeline Ảnh & video như một bài VIDEO đã duyệt.
     * Idempotent theo {@code livestreamSessionId}.
     */
    @Transactional
    public void publishLivestreamRecording(
            UUID tourId,
            UUID sessionId,
            UUID guideAccountId,
            UUID checkpointId,
            String title,
            String s3ObjectKey,
            Instant capturedAt,
            String thumbnailUrl) {
        if (tourId == null || sessionId == null || guideAccountId == null || !StringUtils.hasText(s3ObjectKey)) {
            return;
        }
        if (tourMediaRepository.findIdByLivestreamSessionId(sessionId.toString()).isPresent()) {
            return;
        }

        String filename = s3ObjectKey.contains("/")
                ? s3ObjectKey.substring(s3ObjectKey.lastIndexOf('/') + 1)
                : s3ObjectKey;
        DocumentMetadata metadata = mediaStorageService.registerExistingObject(
                s3ObjectKey,
                filename,
                "video/mp4",
                0);

        Map<String, Object> interactions = new LinkedHashMap<>();
        interactions.put("likes", new ArrayList<>());
        interactions.put("comments", new ArrayList<>());
        interactions.put("livestreamSessionId", sessionId.toString());
        interactions.put("source", "LIVESTREAM_VOD");
        if (StringUtils.hasText(thumbnailUrl)) {
            interactions.put("thumbnailUrl", thumbnailUrl.trim());
        }

        String caption = StringUtils.hasText(title) ? title.trim() : "Bản ghi livestream";

        TourMedia media = new TourMedia();
        media.setTourId(tourId);
        media.setCheckpointId(checkpointId);
        media.setUploaderAccountId(guideAccountId);
        media.setUploaderRole("GUIDE");
        media.setDocumentMetadataId(metadata.getId());
        media.setMediaType(MediaType.VIDEO);
        media.setStatus(MediaStatus.APPROVED);
        media.setCaption(caption);
        media.setFaceProcessingStatus(FaceProcessingStatus.NOT_REQUIRED);
        media.setCapturedAt(capturedAt);
        media.setInteractions(interactions);
        media = tourMediaRepository.save(media);

        recordAudit(media.getId(), guideAccountId, "LIVESTREAM_VOD",
                "Published livestream recording " + sessionId);
        publishSearchOutbox("MEDIA_APPROVED", media);
        publishMediaEvent("MEDIA_UPLOADED",
                MediaEventPayload.builder()
                        .mediaId(media.getId())
                        .tourId(tourId)
                        .uploaderAccountId(guideAccountId)
                        .mediaType(MediaType.VIDEO.name())
                        .status(media.getStatus().name())
                        .faceProcessingStatus(media.getFaceProcessingStatus().name())
                        .detectedFaceCount(0)
                        .build());
    }

    @Transactional
    public List<MediaUploadResponse> uploadBatchAsAccompanyingParent(
            UUID actorId,
            String actorRole,
            Set<String> authorities,
            UUID tourId,
            UUID activityId,
            UUID checkpointId,
            UUID groupId,
            String caption,
            List<MultipartFile> files) {
        validateUploadBatch(files);
        // Cả lô chia chung một group_id để client gom lại thành MỘT bài đăng nhiều ảnh/video.
        // Client tự truyền groupId thì tôn trọng; không truyền thì sinh mới cho lô này.
        UUID postGroupId = groupId != null ? groupId : UUID.randomUUID();
        return files.stream()
                .map(file -> uploadAsAccompanyingParent(
                        actorId,
                        actorRole,
                        authorities,
                        tourId,
                        activityId,
                        checkpointId,
                        postGroupId,
                        caption,
                        file))
                .toList();
    }

    private void assertValidOperationPlan(UUID tourId) {
        if (tourId == null || ZERO_UUID.equals(tourId)) {
            throw new AppException("MED-002", "tourId must be a valid operation plan id", HttpStatus.BAD_REQUEST);
        }
        String status;
        try {
            status = jdbcTemplate.queryForObject(
                    "SELECT status FROM operation_plans WHERE id = ?",
                    String.class,
                    tourId);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new AppException("MED-020", "Operation plan not found for media upload", HttpStatus.NOT_FOUND);
        }
        if (status == null || status.isBlank()) {
            throw new AppException("MED-020", "Operation plan not found for media upload", HttpStatus.NOT_FOUND);
        }
        // Tour đã COMPLETED: chỉ xem media trong cửa sổ retention, không nhận upload mới.
        if ("COMPLETED".equalsIgnoreCase(status.trim())) {
            throw new AppException(
                    "MED-030",
                    "Cannot upload media after the tour is completed",
                    HttpStatus.CONFLICT);
        }
    }

    @Transactional(readOnly = true)
    public Page<MediaItemResponse> getTourTimeline(
            UUID actorId,
            UUID tourId,
            MediaTimelineFilter filter,
            UUID studentId,
            Pageable pageable) {
        return getTourTimeline(actorId, Set.of("MEDIA_VIEW"), tourId, filter, studentId, null, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<MediaItemResponse> getTourTimeline(
            UUID actorId,
            Set<String> authorities,
            UUID tourId,
            MediaTimelineFilter filter,
            UUID studentId,
            String studentName,
            UUID activityId,
            UUID checkpointId,
            Pageable pageable) {
        accessPolicyService.assertCanViewTourMedia(actorId, authorities, tourId);
        MediaTimelineFilter effectiveFilter = filter == null ? MediaTimelineFilter.ALL : filter;
        List<MediaStatus> visibleStatuses = List.of(MediaStatus.APPROVED);
        String normalizedStudentName = normalizeStudentName(studentName);

        Page<TourMedia> page = switch (effectiveFilter) {
            case PHOTOS -> tourMediaRepository.findTimeline(
                    tourId,
                    MediaType.IMAGE,
                    activityId,
                    checkpointId,
                    visibleStatuses,
                    pageable);
            case VIDEOS -> tourMediaRepository.findTimeline(
                    tourId,
                    MediaType.VIDEO,
                    activityId,
                    checkpointId,
                    visibleStatuses,
                    pageable);
            case MY_CHILD -> {
                accessPolicyService.assertCanViewChildMediaByIdOrName(actorId, authorities, tourId, studentId, normalizedStudentName);
                UUID scopedStudentId = resolveSearchableStudentId(actorId, authorities, tourId, studentId, normalizedStudentName);
                if (scopedStudentId != null) {
                    yield tourMediaRepository.findVisibleMediaForStudent(
                            tourId,
                            scopedStudentId,
                            null,
                            activityId,
                            checkpointId,
                            visibleStatuses,
                            matchThreshold,
                            pageable);
                }
                yield tourMediaRepository.findVisibleMediaForStudentName(
                        tourId,
                        normalizedStudentName,
                        null,
                        activityId,
                        checkpointId,
                        visibleStatuses,
                        matchThreshold,
                        pageable);
            }
            case ALL -> tourMediaRepository.findTimeline(
                    tourId,
                    null,
                    activityId,
                    checkpointId,
                    visibleStatuses,
                    pageable);
        };

        List<MediaItemResponse> visibleItems = page.getContent().stream()
                .filter(media -> isVisibleToViewer(media, actorId))
                .map(media -> toItemResponse(media, actorId, authorities))
                .toList();
        return new PageImpl<>(visibleItems, pageable, page.getTotalElements());
    }

    /**
     * Giáo viên/HDV/điều hành (có MEDIA_SEARCH_ALL_STUDENTS) tìm được mọi học sinh trong tour.
     * Phụ huynh chỉ được tìm chính con mình: studentId phải nằm trong danh sách con đã liên kết,
     * và nếu không truyền studentId thì tự suy ra khi phụ huynh chỉ có một con trong chuyến đi.
     */
    private UUID resolveSearchableStudentId(
            UUID actorId,
            Set<String> authorities,
            UUID tourId,
            UUID studentId,
            String studentName) {
        if (accessPolicyService.canSearchAllStudents(actorId, authorities)) {
            return studentId;
        }
        List<UUID> linkedStudentIds = findLinkedRosterStudentIds(actorId, tourId);
        if (linkedStudentIds.isEmpty()) {
            throw new AppException(
                    "MED-022",
                    "Actor can only search media of their own child on this tour",
                    HttpStatus.FORBIDDEN);
        }
        if (studentId != null) {
            if (!linkedStudentIds.contains(studentId)) {
                throw new AppException(
                        "MED-022",
                        "Actor can only search media of their own child on this tour",
                        HttpStatus.FORBIDDEN);
            }
            return studentId;
        }
        if (linkedStudentIds.size() == 1) {
            return linkedStudentIds.get(0);
        }
        throw new AppException(
                "MED-023",
                "studentId is required because several linked children join this tour"
                        + (StringUtils.hasText(studentName) ? "; searching by name is not allowed here" : ""),
                HttpStatus.BAD_REQUEST);
    }

    /**
     * roster student id (booking_roster_students.id) của các con đã liên kết với tài khoản trong tour.
     * Bảng parent_links chứa hai loại liên kết khác nhau và phải nhận cả hai:
     * TRIP (ParentTripLink — luồng mời phụ huynh theo chuyến đi, khoá bằng roster_student_id +
     * operation_plan_id, đây là đường dùng thực tế) và CHILD (ParentChildService — liên kết cha–con
     * dài hạn). Không dùng riêng student_id: cột đó rỗng trong dữ liệu hiện tại và DB không có
     * bảng students, nên lọc theo nó sẽ chặn nhầm mọi phụ huynh.
     */
    private List<UUID> findLinkedRosterStudentIds(UUID actorId, UUID tourId) {
        return jdbcTemplate.queryForList("""
                SELECT DISTINCT brs.id
                FROM booking_roster_students brs
                JOIN parent_links pl
                    ON (
                        (pl.link_type = 'TRIP'
                            AND pl.roster_student_id = brs.id
                            AND pl.operation_plan_id = brs.operation_plan_id)
                        OR (pl.link_type = 'CHILD'
                            AND (pl.roster_student_id = brs.id
                                 OR (pl.student_id IS NOT NULL AND pl.student_id = brs.student_id)))
                       )
                   AND COALESCE(pl.status, 'ACTIVE') IN ('ACTIVE', 'VERIFIED')
                   AND COALESCE(pl.link_status, 'ACTIVE') = 'ACTIVE'
                   AND pl.revoked_at IS NULL
                   AND (pl.expires_at IS NULL OR pl.expires_at > now())
                LEFT JOIN user_profiles up
                    ON up.id = pl.parent_profile_id
                WHERE brs.operation_plan_id = ?
                  AND (up.account_id = ? OR pl.parent_user_id = ?)
                """,
                UUID.class,
                tourId,
                actorId,
                actorId);
    }

    @Transactional(readOnly = true)
    public Page<MediaItemResponse> getReviewQueue(UUID actorId, UUID tourId, Pageable pageable) {
        return getReviewQueue(actorId, Set.of("MEDIA_MODERATE"), tourId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<MediaItemResponse> getReviewQueue(UUID actorId, Set<String> authorities, UUID tourId, Pageable pageable) {
        accessPolicyService.assertCanModerate(actorId, authorities);
        return getReviewQueueFromDatabase(tourId, pageable);
    }

    @Transactional(readOnly = true)
    public MediaItemResponse getMedia(UUID actorId, UUID mediaId) {
        return getMedia(actorId, Set.of("MEDIA_VIEW"), mediaId);
    }

    @Transactional(readOnly = true)
    public MediaItemResponse getMedia(UUID actorId, Set<String> authorities, UUID mediaId) {
        TourMedia media = findMedia(mediaId);
        accessPolicyService.assertCanViewTourMedia(actorId, authorities, media.getTourId());
        if (media.getStatus() != MediaStatus.APPROVED) {
            throw new AppException("MED-008", "Media item is not visible", HttpStatus.FORBIDDEN);
        }
        assertLivestreamVodVisible(actorId, media);
        return toItemResponse(media, actorId, authorities);
    }

    @Transactional
    public MediaItemResponse toggleLike(UUID actorId, Set<String> authorities, UUID mediaId) {
        TourMedia media = findVisibleMediaForInteraction(actorId, authorities, mediaId);
        Map<String, Object> interactions = mutableInteractions(media);
        List<Map<String, Object>> likes = new ArrayList<>(mapper.objectList(interactions.get("likes")));
        boolean removed = likes.removeIf(like -> actorId.equals(uuid(like.get("accountId"))));
        if (!removed) {
            Map<String, Object> like = new LinkedHashMap<>();
            like.put("accountId", actorId.toString());
            like.put("likedAt", Instant.now().toString());
            likes.add(like);
        }
        interactions.put("likes", likes);
        media.setInteractions(interactions);
        TourMedia saved = tourMediaRepository.save(media);
        recordAudit(saved.getId(), actorId, removed ? "UNLIKE" : "LIKE", "Updated media like");
        return toItemResponse(saved, actorId, authorities);
    }

    @Transactional
    public MediaItemResponse addComment(
            UUID actorId,
            Set<String> authorities,
            UUID mediaId,
            MediaCommentRequest request) {
        TourMedia media = findVisibleMediaForInteraction(actorId, authorities, mediaId);
        String content = request == null ? null : request.content();
        validateComment(content);

        Map<String, Object> interactions = mutableInteractions(media);
        List<Map<String, Object>> comments = new ArrayList<>(mapper.objectList(interactions.get("comments")));
        Map<String, Object> comment = new LinkedHashMap<>();
        comment.put("id", UUID.randomUUID().toString());
        comment.put("accountId", actorId.toString());
        // Lưu kèm tên người viết để người xem khác đọc được bình luận mà không phải tra hồ sơ.
        comment.put("authorName", accountDisplayNameResolver.resolve(actorId));
        comment.put("content", content.trim());
        comment.put("createdAt", Instant.now().toString());
        comments.add(comment);
        interactions.put("comments", comments);
        media.setInteractions(interactions);
        TourMedia saved = tourMediaRepository.save(media);
        recordAudit(saved.getId(), actorId, "COMMENT", "Added media comment");
        return toItemResponse(saved, actorId, authorities);
    }

    @Transactional
    public MediaItemResponse updateMedia(UUID actorId, Set<String> authorities, UUID mediaId, UpdateMediaRequest request) {
        accessPolicyService.assertCanManage(actorId, authorities);
        TourMedia media = findMedia(mediaId);
        if (request == null) {
            throw new AppException("MED-029", "Media update request is required", HttpStatus.BAD_REQUEST);
        }
        if (request.caption() != null) {
            validateCaption(request.caption());
            media.setCaption(request.caption().trim());
        }
        if (request.activityId() != null) {
            media.setActivityId(request.activityId());
        }
        if (request.checkpointId() != null) {
            media.setCheckpointId(request.checkpointId());
        }
        if (request.groupId() != null) {
            media.setGroupId(request.groupId());
        }
        TourMedia saved = tourMediaRepository.save(media);
        recordAudit(saved.getId(), actorId, "UPDATE", "Updated media metadata");
        publishSearchOutbox("MEDIA_UPDATED", saved);
        return toItemResponse(saved, actorId, authorities);
    }

    @Transactional
    public MediaItemResponse moderate(UUID actorId, UUID mediaId, ModerateMediaRequest request) {
        return moderate(actorId, Set.of("MEDIA_MODERATE"), mediaId, request);
    }

    @Transactional
    public MediaItemResponse moderate(UUID actorId, Set<String> authorities, UUID mediaId, ModerateMediaRequest request) {
        accessPolicyService.assertCanModerate(actorId, authorities);
        validateModerationRequest(request);
        TourMedia media = findMedia(mediaId);
        assertPendingReview(media);

        if ("APPROVE".equals(request.decision())) {
            media.setStatus(MediaStatus.APPROVED);
            media.setRejectionReason(null);
            recordAudit(media.getId(), actorId, "APPROVE", "Media approved");
        } else {
            media.setStatus(MediaStatus.REJECTED);
            media.setRejectionReason(StringUtils.hasText(request.reason()) ? request.reason() : "Rejected by moderator");
            recordAudit(media.getId(), actorId, "REJECT", media.getRejectionReason());
        }
        media.setReviewedAt(Instant.now());
        media.setReviewedByAccountId(actorId);
        TourMedia saved = tourMediaRepository.save(media);

        publishMediaEvent(
                "APPROVE".equals(request.decision()) ? "MEDIA_APPROVED" : "MEDIA_REJECTED",
                MediaEventPayload.builder()
                        .mediaId(mediaId)
                        .tourId(saved.getTourId())
                        .status(saved.getStatus().name())
                        .moderationDecision(request.decision())
                        .rejectionReason(saved.getRejectionReason())
                        .build());
        publishSearchOutbox(saved.getStatus() == MediaStatus.APPROVED ? "MEDIA_APPROVED" : "MEDIA_REJECTED", saved);
        notifyUploaderModerationResult(saved);

        return toItemResponse(saved, actorId, authorities);
    }

    private void notifyUploaderModerationResult(TourMedia media) {
        if (media.getUploaderAccountId() == null) {
            return;
        }
        boolean approved = media.getStatus() == MediaStatus.APPROVED;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("mediaId", media.getId().toString());
        payload.put("tourId", media.getTourId().toString());
        payload.put("operationPlanId", media.getTourId().toString());
        payload.put("status", media.getStatus().name());
        payload.put("actionPath", "/management/media-review");
        payload.put("mobileActionPath", "/notifications");
        if (StringUtils.hasText(media.getRejectionReason())) {
            payload.put("rejectionReason", media.getRejectionReason());
        }

        notificationService.createInApp(
                approved ? NotificationType.MEDIA_APPROVED : NotificationType.MEDIA_REJECTED,
                approved ? NotificationPriority.NORMAL : NotificationPriority.HIGH,
                NotificationCategory.ACTIVITY,
                approved ? "Media đã được duyệt" : "Media bị từ chối",
                approved
                        ? "Ảnh/video bạn gửi đã được duyệt và hiển thị trên tour."
                        : "Ảnh/video bạn gửi bị từ chối. Lý do: " + media.getRejectionReason(),
                media.getId(),
                "MEDIA",
                payload,
                approved ? "media.approved" : "media.rejected",
                Set.of(media.getUploaderAccountId()));
    }

    @Transactional
    public MediaItemResponse retryFaceProcessing(UUID actorId, Set<String> authorities, UUID mediaId) {
        accessPolicyService.assertCanModerate(actorId, authorities);
        TourMedia media = findMedia(mediaId);
        if (media.getMediaType() != MediaType.IMAGE) {
            throw new AppException("MED-019", "Only image media can be processed by InsightFace", HttpStatus.CONFLICT);
        }

        DocumentMetadata metadata = findDocumentMetadata(media.getDocumentMetadataId());
        if (metadata == null) {
            mediaFaceMatchRepository.deleteByMediaId(media.getId());
            media.setFaceProcessingStatus(FaceProcessingStatus.FAILED);
            media.setFaceProcessingError("Unable to resolve media storage metadata for face processing");
            TourMedia saved = tourMediaRepository.save(media);
            return mapper.toItemResponse(saved, null, List.of(), actorId);
        }
        if (!isTourMediaImage(metadata)) {
            TourMedia saved = skipFaceProcessing(media);
            recordAudit(saved.getId(), actorId, "SKIP_FACE_PROCESSING", FACE_PROCESSING_SCOPE_MESSAGE);
            return mapper.toItemResponse(saved, mediaStorageService.generatePresignedGetUrl(saved.getDocumentMetadataId()), List.of(), actorId);
        }

        mediaFaceMatchRepository.deleteByMediaId(media.getId());
        media.setFaceProcessingStatus(FaceProcessingStatus.PROCESSING);
        media.setFaceProcessingError(null);
        TourMedia saved = tourMediaRepository.save(media);

        recordAudit(saved.getId(), actorId, "RETRY_FACE_PROCESSING", "Retried InsightFace processing");

        publishMediaEvent("MEDIA_UPLOADED",
                MediaEventPayload.builder()
                        .mediaId(saved.getId())
                        .tourId(saved.getTourId())
                        .mediaType(saved.getMediaType().name())
                        .status(saved.getStatus().name())
                        .faceProcessingStatus(saved.getFaceProcessingStatus().name())
                        .detectedFaceCount(0)
                        .build());

        if (shouldProcessImageInline(saved.getMediaType())) {
            processUploadedMediaFaces(saved.getId());
            saved = findMedia(saved.getId());
        }

        List<MediaFaceMatch> matches = findFaceMatches(saved.getId());
        return mapper.toItemResponse(saved, mediaStorageService.generatePresignedGetUrl(saved.getDocumentMetadataId()), matches, actorId);
    }

    @Transactional
    public MediaItemResponse hideByPolicy(UUID actorId, Set<String> authorities, UUID mediaId, PolicyMediaActionRequest request) {
        accessPolicyService.assertCanHideByPolicy(actorId, authorities);
        requirePolicyReason(request);
        TourMedia media = findMedia(mediaId);
        if (media.getStatus() == MediaStatus.DELETED) {
            throw new AppException("MED-018", "Deleted media cannot be hidden", HttpStatus.CONFLICT);
        }

        media.setStatus(MediaStatus.HIDDEN);
        media.setRejectionReason(request.reason());
        media.setReviewedAt(Instant.now());
        media.setReviewedByAccountId(actorId);
        TourMedia saved = tourMediaRepository.save(media);

        recordAudit(saved.getId(), actorId, "HIDE", request.reason());
        publishPolicyEvent("MEDIA_HIDDEN", saved, request.reason());
        publishSearchOutbox("MEDIA_HIDDEN", saved);
        return toItemResponse(saved, actorId);
    }

    @Transactional
    public MediaItemResponse deleteByPolicy(UUID actorId, Set<String> authorities, UUID mediaId, PolicyMediaActionRequest request) {
        accessPolicyService.assertCanDeleteByPolicy(actorId, authorities);
        requirePolicyReason(request);
        TourMedia media = findMedia(mediaId);
        if (media.getIncidentId() != null) {
            throw new AppException("MED-019", "Incident-linked media cannot be deleted by MEDIA retention policy",
                    HttpStatus.CONFLICT);
        }

        hardDeleteMediaContent(media, actorId, request.reason());
        return toItemResponse(media, actorId);
    }

    /**
     * Post-tour MEDIA retention purge: hard-delete APPROVED media for a completed plan,
     * excluding incident-linked rows and document ids used as incident evidence.
     *
     * @return number of media items purged
     */
    @Transactional
    public int hardDeleteExpiredForTour(UUID tourId, Set<UUID> excludedDocumentMetadataIds, String reason) {
        List<TourMedia> candidates = tourMediaRepository.findByTourIdAndStatusAndIncidentIdIsNull(
                tourId, MediaStatus.APPROVED);
        int deleted = 0;
        Set<UUID> excluded = excludedDocumentMetadataIds == null ? Set.of() : excludedDocumentMetadataIds;
        for (TourMedia media : candidates) {
            if (excluded.contains(media.getDocumentMetadataId())) {
                continue;
            }
            hardDeleteMediaContent(media, null, reason);
            deleted++;
        }
        return deleted;
    }

    private void hardDeleteMediaContent(TourMedia media, UUID actorId, String reason) {
        mediaFaceMatchRepository.deleteByMediaId(media.getId());
        UUID documentId = media.getDocumentMetadataId();
        media.setStatus(MediaStatus.DELETED);
        media.setRejectionReason(reason);
        media.setReviewedAt(Instant.now());
        media.setReviewedByAccountId(actorId);
        tourMediaRepository.save(media);

        try {
            mediaStorageService.delete(documentId);
        } catch (RuntimeException exception) {
            log.warn("Unable to hard-delete media storage for {}: {}", media.getId(), exception.getMessage());
        }

        recordAudit(media.getId(), actorId, "DELETE_BY_POLICY", reason);
        publishPolicyEvent("MEDIA_DELETED_BY_POLICY", media, reason);
        publishSearchOutbox("MEDIA_DELETED_BY_POLICY", media);
    }

    @Transactional
    public void processUploadedMediaFaces(UUID mediaId) {
        TourMedia media = findMedia(mediaId);
        if (media.getMediaType() != MediaType.IMAGE) {
            return;
        }
        if (media.getFaceProcessingStatus() == FaceProcessingStatus.COMPLETED) {
            return;
        }

        DocumentMetadata metadata = findDocumentMetadata(media.getDocumentMetadataId());
        if (metadata == null) {
            media.setFaceProcessingStatus(FaceProcessingStatus.FAILED);
            media.setFaceProcessingError("Unable to resolve media storage metadata for face processing");
            TourMedia failed = tourMediaRepository.save(media);
            publishFaceProcessedEvent(failed, 0);
            return;
        }
        if (!isTourMediaImage(metadata)) {
            TourMedia skipped = skipFaceProcessing(media);
            publishFaceProcessedEvent(skipped, 0);
            return;
        }

        media.setFaceProcessingStatus(FaceProcessingStatus.PROCESSING);
        media.setFaceProcessingError(null);
        mediaFaceMatchRepository.deleteByMediaId(media.getId());

        byte[] bytes;
        try {
            bytes = mediaStorageService.download(media.getDocumentMetadataId());
        } catch (RuntimeException exception) {
            media.setFaceProcessingStatus(FaceProcessingStatus.FAILED);
            media.setFaceProcessingError("Unable to reload media file for face processing");
            TourMedia failed = tourMediaRepository.save(media);
            publishFaceProcessedEvent(failed, 0);
            return;
        }

        processFaces(media, bytes, faceProcessingFilename(metadata, mediaId));
        TourMedia saved = findMedia(mediaId);
        publishFaceProcessedEvent(saved, (int) mediaFaceMatchRepository.countByMediaId(saved.getId()));
        if (saved.getStatus() == MediaStatus.APPROVED) {
            publishSearchOutbox("MEDIA_APPROVED", saved);
        }
    }

    private void processFaces(TourMedia media, byte[] bytes, String filename) {
        Timer.Sample timerSample = mediaMetrics.startFaceProcessingTimer();
        try {
            byte[] insightFaceBytes = bytes;
            String insightFaceFilename = insightFaceFilename(filename);
            InsightFaceEmbeddingResponse embedResponse = insightFaceClient.embed(
                    insightFaceBytes,
                    insightFaceFilename);
            List<InsightFaceEmbeddingResponse.DetectedFace> detectedFaces = embedResponse.safeFaces();
            long matchedStudents = 0;
            for (InsightFaceEmbeddingResponse.DetectedFace detectedFace : detectedFaces) {
                UUID studentId = null;
                String displayName = null;
                BigDecimal confidence = BigDecimal.ZERO;
                if (detectedFace.embedding() != null && !detectedFace.embedding().isEmpty()) {
                    Optional<FaceSearchResult> match = faceVectorService.findBestTourMediaMatch(
                            media.getTourId(),
                            media.getGroupId(),
                            detectedFace.embedding(),
                            candidateThreshold);
                    if (match.isPresent()) {
                        FaceSearchResult best = match.get();
                        studentId = best.rosterStudentId();
                        confidence = best.confidence() == null ? BigDecimal.ZERO : best.confidence();
                        displayName = faceVectorService.lookupRosterStudentDisplayName(studentId);
                        matchedStudents++;
                    }
                }
                MediaFaceMatch faceMatch = toFaceMatch(
                        studentId,
                        displayName,
                        confidence,
                        detectedFace.boundingBox(),
                        detectedFace.providerFaceId());
                faceMatch.setMediaId(media.getId());
                mediaFaceMatchRepository.save(faceMatch);
                mediaMetrics.incrementFaceMatch(faceMatch.getMatchStatus().name());
            }
            log.info(
                    "InsightFace detected {} face(s), matched {} student(s) for media {} tour {}",
                    detectedFaces.size(),
                    matchedStudents,
                    media.getId(),
                    media.getTourId());
            media.setFaceProcessingStatus(FaceProcessingStatus.COMPLETED);
            media.setFaceProcessingError(null);
            mediaMetrics.recordFaceProcessing(timerSample, "completed");
        } catch (InsightFaceUnavailableException exception) {
            media.setFaceProcessingStatus(FaceProcessingStatus.FAILED);
            media.setFaceProcessingError(exception.getMessage());
            mediaMetrics.recordFaceProcessing(timerSample, "failed");
        }
        tourMediaRepository.save(media);
    }

    private DocumentMetadata findDocumentMetadata(UUID documentMetadataId) {
        if (documentMetadataId == null) {
            return null;
        }
        return documentMetadataRepository.findById(documentMetadataId).orElse(null);
    }

    private boolean isTourMediaImage(DocumentMetadata metadata) {
        if (metadata == null || !StringUtils.hasText(metadata.getObjectKey())) {
            return false;
        }
        String mimeType = metadata.getMimeType() == null
                ? ""
                : metadata.getMimeType().toLowerCase(Locale.ROOT);
        return metadata.getObjectKey().startsWith(TOUR_MEDIA_PREFIX) && mimeType.startsWith("image/");
    }

    private TourMedia skipFaceProcessing(TourMedia media) {
        mediaFaceMatchRepository.deleteByMediaId(media.getId());
        media.setFaceProcessingStatus(FaceProcessingStatus.NOT_REQUIRED);
        media.setFaceProcessingError(null);
        return tourMediaRepository.save(media);
    }

    private String faceProcessingFilename(DocumentMetadata metadata, UUID mediaId) {
        if (metadata != null && StringUtils.hasText(metadata.getOriginalFilename())) {
            return metadata.getOriginalFilename();
        }
        return "media-" + mediaId + ".jpg";
    }

    private byte[] prepareImageBytesForInsightFace(byte[] bytes) {
        return InsightFaceImageNormalizer.normalizeOrOriginal(bytes);
    }

    private String insightFaceFilename(String filename) {
        if (!StringUtils.hasText(filename)) {
            return "media.jpg";
        }
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return filename;
        }
        int dotIndex = filename.lastIndexOf('.');
        return (dotIndex > 0 ? filename.substring(0, dotIndex) : filename) + ".jpg";
    }

    private MediaFaceMatch toFaceMatch(
            UUID studentId,
            String studentDisplayName,
            BigDecimal confidence,
            String boundingBox,
            String providerFaceId) {
        BigDecimal safeConfidence = confidence == null ? BigDecimal.ZERO : confidence;
        MediaFaceMatch match = new MediaFaceMatch();
        match.setId(UUID.randomUUID());
        match.setStudentId(studentId);
        match.setStudentDisplayName(studentDisplayName);
        match.setConfidence(safeConfidence);
        match.setBoundingBox(boundingBox);
        match.setProvider("InsightFace");
        match.setProviderFaceId(providerFaceId);
        if (studentId == null) {
            match.setMatchStatus(FaceMatchStatus.UNKNOWN);
        } else if (safeConfidence.compareTo(matchThreshold) >= 0) {
            match.setMatchStatus(FaceMatchStatus.MATCHED);
        } else {
            match.setMatchStatus(FaceMatchStatus.LOW_CONFIDENCE);
        }
        return match;
    }

    private boolean shouldProcessImageInline(MediaType mediaType) {
        return mediaType == MediaType.IMAGE && !kafkaEnabled;
    }

    private MediaItemResponse toItemResponse(TourMedia media) {
        return toItemResponse(media, null, Set.of());
    }

    private MediaItemResponse toItemResponse(TourMedia media, UUID viewerAccountId) {
        return toItemResponse(media, viewerAccountId, Set.of());
    }

    private MediaItemResponse toItemResponse(TourMedia media, UUID viewerAccountId, Set<String> authorities) {
        applyLivestreamThumbnailFallback(media);
        String url = mediaStorageService.generatePresignedGetUrl(media.getDocumentMetadataId());
        List<MediaFaceMatch> matches = findFaceMatches(media.getId());
        // Phụ huynh (không có quyền MEDIA_SEARCH_ALL_STUDENTS): chỉ thấy faceMatches của con mình đã liên kết trên tour.
        if (viewerAccountId != null && !accessPolicyService.canSearchAllStudents(viewerAccountId, authorities)) {
            List<UUID> linkedStudentIds = findLinkedRosterStudentIds(viewerAccountId, media.getTourId());
            if (linkedStudentIds.isEmpty()) {
                matches = List.of();
            } else {
                matches = matches.stream()
                        .filter(m -> m.getStudentId() != null && linkedStudentIds.contains(m.getStudentId()))
                        .toList();
            }
        }
        // media_face_matches lưu tên đã che; giải mã tên thật ở đây để chỉ response mới có
        // tên đầy đủ, dữ liệu trong DB giữ nguyên dạng che.
        return mapper.toItemResponse(media, url, matches, viewerAccountId, resolveFullNames(matches));
    }

    private void applyLivestreamThumbnailFallback(TourMedia media) {
        if (StringUtils.hasText(mapper.thumbnailUrl(media.getInteractions()))) {
            return;
        }
        UUID sessionId = mapper.livestreamSessionId(media.getInteractions());
        if (sessionId == null) {
            return;
        }
        String thumbnail = lookupLivestreamThumbnail(sessionId);
        if (!StringUtils.hasText(thumbnail)) {
            return;
        }
        Map<String, Object> interactions = mutableInteractions(media);
        interactions.put("thumbnailUrl", thumbnail);
        media.setInteractions(interactions);
    }

    private String lookupLivestreamThumbnail(UUID sessionId) {
        try {
            return jdbcTemplate.query(
                    "SELECT thumbnail_url FROM livestream_sessions WHERE id = ?",
                    rs -> rs.next() ? rs.getString(1) : null,
                    sessionId);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private Map<UUID, String> resolveFullNames(List<MediaFaceMatch> matches) {
        if (matches == null || matches.isEmpty()) {
            return Map.of();
        }
        return rosterStudentNameResolver.resolveByRosterStudentIds(
                matches.stream()
                        .map(MediaFaceMatch::getStudentId)
                        .filter(java.util.Objects::nonNull)
                        .toList());
    }

    private Page<MediaItemResponse> getReviewQueueFromDatabase(UUID tourId, Pageable pageable) {
        String groupSelect = hasTourMediaGroupIdColumn()
                ? "tm.group_id"
                : "NULL::uuid";
        StringBuilder where = new StringBuilder("WHERE tm.status = ?\n");
        List<Object> params = new java.util.ArrayList<>();
        params.add(MediaStatus.PENDING_REVIEW.name());
        if (tourId != null) {
            where.append("  AND tm.tour_id = ?\n");
            params.add(tourId);
        }

        Long total = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM tour_media tm
                %s
                """.formatted(where),
                Long.class,
                params.toArray());

        List<Object> pageParams = new java.util.ArrayList<>(params);
        pageParams.add(pageable.getPageSize());
        pageParams.add(pageable.getOffset());
        List<MediaItemResponse> items = jdbcTemplate.query("""
                SELECT
                    tm.id,
                    tm.tour_id,
                    tm.activity_id,
                    tm.checkpoint_id,
                    %s AS group_id,
                    tm.uploader_account_id,
                    tm.uploader_role,
                    tm.document_metadata_id,
                    tm.media_type,
                    tm.status,
                    tm.caption,
                    tm.rejection_reason,
                    tm.face_processing_status,
                    tm.face_processing_error,
                    tm.captured_at,
                    tm.created_at
                FROM tour_media tm
                %s
                ORDER BY %s
                LIMIT ? OFFSET ?
                """.formatted(groupSelect, where, reviewQueueOrderBy(pageable.getSort())),
                (rs, rowNum) -> {
                    UUID documentMetadataId = rs.getObject("document_metadata_id", UUID.class);
                    return new MediaItemResponse(
                            rs.getObject("id", UUID.class),
                            rs.getObject("tour_id", UUID.class),
                            rs.getObject("activity_id", UUID.class),
                            rs.getObject("checkpoint_id", UUID.class),
                            rs.getObject("group_id", UUID.class),
                            rs.getObject("uploader_account_id", UUID.class),
                            rs.getString("uploader_role"),
                            documentMetadataId,
                            mediaStorageService.generatePresignedGetUrl(documentMetadataId),
                            MediaType.valueOf(rs.getString("media_type")),
                            MediaStatus.valueOf(rs.getString("status")),
                            rs.getString("caption"),
                            rs.getString("rejection_reason"),
                            FaceProcessingStatus.valueOf(rs.getString("face_processing_status")),
                            rs.getString("face_processing_error"),
                            instant(rs.getTimestamp("captured_at")),
                            instant(rs.getTimestamp("created_at")),
                            mapper.toFaceResponses(findFaceMatches(rs.getObject("id", UUID.class))),
                            mapper.toInteractionResponse(null, null),
                            null,
                            null);
                },
                pageParams.toArray());

        return new PageImpl<>(items, pageable, total == null ? items.size() : total);
    }

    private String reviewQueueOrderBy(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return "tm.created_at DESC";
        }
        return sort.stream()
                .map(order -> {
                    String column = switch (order.getProperty()) {
                        case "createdAt", "created_at" -> "tm.created_at";
                        case "capturedAt", "captured_at" -> "tm.captured_at";
                        case "status" -> "tm.status";
                        case "mediaType", "media_type" -> "tm.media_type";
                        default -> "tm.created_at";
                    };
                    return column + (order.isAscending() ? " ASC" : " DESC");
                })
                .distinct()
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private List<MediaFaceMatch> findFaceMatches(UUID mediaId) {
        if (mediaId == null) {
            return List.of();
        }
        return mediaFaceMatchRepository.findByMediaId(mediaId);
    }

    private TourMedia findVisibleMediaForInteraction(UUID actorId, Set<String> authorities, UUID mediaId) {
        TourMedia media = findMedia(mediaId);
        accessPolicyService.assertCanViewTourMedia(actorId, authorities, media.getTourId());
        if (media.getStatus() != MediaStatus.APPROVED) {
            throw new AppException("MED-008", "Media item is not visible", HttpStatus.FORBIDDEN);
        }
        assertLivestreamVodVisible(actorId, media);
        return media;
    }

    private Map<String, Object> mutableInteractions(TourMedia media) {
        Map<String, Object> source = media.getInteractions();
        Map<String, Object> interactions = new LinkedHashMap<>();
        if (source != null) {
            interactions.putAll(source);
        }
        interactions.put("likes", new ArrayList<>(mapper.objectList(interactions.get("likes"))));
        interactions.put("comments", new ArrayList<>(mapper.objectList(interactions.get("comments"))));
        return interactions;
    }

    private UUID uuid(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return UUID.fromString(value.toString());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }

    private boolean hasTourMediaGroupIdColumn() {
        Boolean cached = tourMediaHasGroupIdColumn;
        if (cached != null) {
            return cached;
        }
        boolean exists = hasColumn("public", "tour_media", "group_id");
        tourMediaHasGroupIdColumn = exists;
        return exists;
    }

    private boolean hasColumn(String schema, String table, String column) {
        try {
            Boolean exists = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1
                        FROM information_schema.columns
                        WHERE table_schema = ?
                          AND table_name = ?
                          AND column_name = ?
                    )
                    """,
                    Boolean.class,
                    schema,
                    table,
                    column);
            return Boolean.TRUE.equals(exists);
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private boolean isVisibleToViewer(TourMedia media, UUID actorId) {
        UUID sessionId = mapper.livestreamSessionId(media.getInteractions());
        if (sessionId == null) {
            return true;
        }
        if (livestreamVodVisibilityChecker == null) {
            return true;
        }
        return livestreamVodVisibilityChecker.canViewLivestreamVod(actorId, sessionId);
    }

    private void assertLivestreamVodVisible(UUID actorId, TourMedia media) {
        if (!isVisibleToViewer(media, actorId)) {
            throw new AppException("MED-008", "Media item is not visible", HttpStatus.FORBIDDEN);
        }
    }

    private TourMedia findMedia(UUID mediaId) {
        return tourMediaRepository.findById(mediaId)
                .orElseThrow(() -> new AppException("MED-004", "Media item not found", HttpStatus.NOT_FOUND));
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException("MED-003", "Media file is required", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > MAX_UPLOAD_SIZE_BYTES) {
            throw new AppException("MED-013", "Media file exceeds 10 MB limit", HttpStatus.BAD_REQUEST);
        }
        resolveMediaType(resolveContentType(file));
    }

    private void validateUploadBatch(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new AppException("MED-026", "At least one media file is required", HttpStatus.BAD_REQUEST);
        }
        if (files.size() > 20) {
            throw new AppException("MED-027", "Batch upload supports at most 20 media files", HttpStatus.BAD_REQUEST);
        }
    }

    private String resolveContentType(MultipartFile file) {
        if (file == null) {
            return null;
        }
        if (StringUtils.hasText(file.getContentType())) {
            return file.getContentType();
        }
        String filename = file.getOriginalFilename();
        if (!StringUtils.hasText(filename)) {
            return null;
        }
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        if (lower.endsWith(".mp4")) {
            return "video/mp4";
        }
        if (lower.endsWith(".mov")) {
            return "video/quicktime";
        }
        if (lower.endsWith(".webm")) {
            return "video/webm";
        }
        return null;
    }

    private void validateCaption(String caption) {
        if (caption != null && caption.length() > 500) {
            throw new AppException("MED-016", "Caption must not exceed 500 characters", HttpStatus.BAD_REQUEST);
        }
    }

    private void validateComment(String content) {
        if (!StringUtils.hasText(content)) {
            throw new AppException("MED-024", "Comment content is required", HttpStatus.BAD_REQUEST);
        }
        if (content.trim().length() > 500) {
            throw new AppException("MED-025", "Comment must not exceed 500 characters", HttpStatus.BAD_REQUEST);
        }
    }

    private void validateModerationRequest(ModerateMediaRequest request) {
        if (request == null || !Set.of("APPROVE", "REJECT").contains(request.decision())) {
            throw new AppException("MED-014", "Moderation decision must be APPROVE or REJECT", HttpStatus.BAD_REQUEST);
        }
        if ("REJECT".equals(request.decision()) && !StringUtils.hasText(request.reason())) {
            throw new AppException("MED-015", "Rejection reason is required", HttpStatus.BAD_REQUEST);
        }
    }

    private void assertPendingReview(TourMedia media) {
        if (media.getStatus() != MediaStatus.PENDING_REVIEW) {
            throw new AppException("MED-012", "Only pending media can be moderated", HttpStatus.CONFLICT);
        }
    }

    private void requirePolicyReason(PolicyMediaActionRequest request) {
        if (request == null || !StringUtils.hasText(request.reason())) {
            throw new AppException("MED-015", "Policy action reason is required", HttpStatus.BAD_REQUEST);
        }
    }

    private MediaType resolveMediaType(String contentType) {
        if (IMAGE_MIME_TYPES.contains(contentType)) {
            return MediaType.IMAGE;
        }
        if (VIDEO_MIME_TYPES.contains(contentType)) {
            return MediaType.VIDEO;
        }
        throw new AppException("MED-005", "Unsupported media type", HttpStatus.BAD_REQUEST);
    }

    private String normalizeStudentName(String studentName) {
        if (!StringUtils.hasText(studentName)) {
            return null;
        }
        return studentName.trim().toLowerCase();
    }

    private byte[] readFile(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new AppException("MED-007", "Unable to read uploaded media", HttpStatus.BAD_REQUEST);
        }
    }

    private void recordAudit(UUID mediaId, UUID actorId, String action, String detail) {
        AuditLog log = AuditLog.of("MEDIA", action, actorId, mediaId, "MEDIA");
        log.setPayload(Map.of("detail", detail != null ? detail : ""));
        auditLogRepository.save(log);
    }

    private void publishPolicyEvent(String eventType, TourMedia media, String reason) {
        publishMediaEvent(eventType,
                MediaEventPayload.builder()
                        .mediaId(media.getId())
                        .tourId(media.getTourId())
                        .status(media.getStatus().name())
                        .rejectionReason(reason)
                        .build());
    }

    private void publishFaceProcessedEvent(TourMedia media, int detectedFaceCount) {
        publishMediaEvent("MEDIA_FACE_PROCESSED",
                MediaEventPayload.builder()
                        .mediaId(media.getId())
                        .tourId(media.getTourId())
                        .mediaType(media.getMediaType().name())
                        .status(media.getStatus().name())
                        .faceProcessingStatus(media.getFaceProcessingStatus().name())
                        .detectedFaceCount(detectedFaceCount)
                        .build());
    }

    private void publishMediaEvent(String eventType, MediaEventPayload payload) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            kafkaEventPublisher.publishMediaEvent(eventType, payload);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                kafkaEventPublisher.publishMediaEvent(eventType, payload);
            }
        });
    }

    private void publishSearchOutbox(String eventType, TourMedia media) {
        if (!kafkaEnabled) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("mediaId", media.getId());
        payload.put("tourId", media.getTourId());
        payload.put("status", media.getStatus().name());
        payload.put("faceProcessingStatus", media.getFaceProcessingStatus().name());
        payload.put("eventCreatedAt", Instant.now().toString());
        kafkaEventPublisher.publishElasticsearchSyncEvent(eventType, payload);
    }
}
