package com.ventourkids.features.media.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.dto.InsightFaceRecognitionResponse;
import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.dto.MediaTimelineFilter;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.dto.ModerateMediaRequest;
import com.ventourkids.features.media.dto.PolicyMediaActionRequest;
import com.ventourkids.features.media.entity.FaceMatchStatus;
import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.media.entity.MediaAuditEvent;
import com.ventourkids.features.media.entity.MediaFaceMatch;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;
import com.ventourkids.features.media.entity.TourMedia;
import com.ventourkids.features.media.event.MediaEventPayload;
import com.ventourkids.features.media.mapper.TourMediaMapper;
import com.ventourkids.features.media.repository.MediaAuditEventRepository;
import com.ventourkids.features.media.repository.MediaFaceMatchRepository;
import com.ventourkids.features.media.repository.TourMediaRepository;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import io.micrometer.core.instrument.Timer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class TourMediaService {
    private static final Set<String> IMAGE_MIME_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final Set<String> VIDEO_MIME_TYPES = Set.of("video/mp4", "video/quicktime", "video/webm");
    private static final long MAX_UPLOAD_SIZE_BYTES = 10L * 1024L * 1024L;

    private final TourMediaRepository tourMediaRepository;
    private final MediaFaceMatchRepository mediaFaceMatchRepository;
    private final MediaAuditEventRepository mediaAuditEventRepository;
    private final MediaStorageService mediaStorageService;
    private final InsightFaceClient insightFaceClient;
    private final MediaAccessPolicyService accessPolicyService;
    private final TourMediaMapper mapper;
    private final BigDecimal matchThreshold;
    private final KafkaEventPublisher kafkaEventPublisher;
    private final MediaMetrics mediaMetrics;

    public TourMediaService(
            TourMediaRepository tourMediaRepository,
            MediaFaceMatchRepository mediaFaceMatchRepository,
            MediaAuditEventRepository mediaAuditEventRepository,
            MediaStorageService mediaStorageService,
            InsightFaceClient insightFaceClient,
            MediaAccessPolicyService accessPolicyService,
            TourMediaMapper mapper,
            @Value("${media.insightface.match-threshold:0.72}") BigDecimal matchThreshold,
            KafkaEventPublisher kafkaEventPublisher,
            MediaMetrics mediaMetrics) {
        this.tourMediaRepository = tourMediaRepository;
        this.mediaFaceMatchRepository = mediaFaceMatchRepository;
        this.mediaAuditEventRepository = mediaAuditEventRepository;
        this.mediaStorageService = mediaStorageService;
        this.insightFaceClient = insightFaceClient;
        this.accessPolicyService = accessPolicyService;
        this.mapper = mapper;
        this.matchThreshold = matchThreshold;
        this.kafkaEventPublisher = kafkaEventPublisher;
        this.mediaMetrics = mediaMetrics;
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
        validateUpload(file);
        validateCaption(caption);

        byte[] bytes = readFile(file);
        MediaType mediaType = resolveMediaType(file.getContentType());
        DocumentMetadata metadata = mediaStorageService.uploadTourMedia(
                bytes,
                file.getOriginalFilename(),
                file.getContentType(),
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
        media.setStatus(MediaStatus.PENDING_REVIEW);
        media.setCaption(caption);
        media.setFaceProcessingStatus(mediaType == MediaType.IMAGE
                ? FaceProcessingStatus.PROCESSING
                : FaceProcessingStatus.NOT_REQUIRED);
        media = tourMediaRepository.save(media);

        if (mediaType == MediaType.IMAGE) {
            processFaces(media, bytes, file.getOriginalFilename());
        }

        recordAudit(media.getId(), actorId, "UPLOAD", "Uploaded media for tour " + tourId);
        List<MediaFaceMatch> matches = mediaFaceMatchRepository.findByMedia_IdOrderByConfidenceDesc(media.getId());

        // --- Kafka: publish media.events ---
        kafkaEventPublisher.publishMediaEvent("MEDIA_UPLOADED",
                MediaEventPayload.builder()
                        .mediaId(media.getId())
                        .tourId(tourId)
                        .uploaderAccountId(actorId)
                        .mediaType(mediaType.name())
                        .status(media.getStatus().name())
                        .faceProcessingStatus(media.getFaceProcessingStatus().name())
                        .detectedFaceCount(matches.size())
                        .build());

        // --- Prometheus: upload counter ---
        mediaMetrics.incrementUpload(mediaType.name());

        return mapper.toUploadResponse(media, matches);
    }

    @Transactional(readOnly = true)
    public Page<MediaItemResponse> getTourTimeline(
            UUID actorId,
            UUID tourId,
            MediaTimelineFilter filter,
            UUID studentId,
            Pageable pageable) {
        return getTourTimeline(actorId, Set.of("MEDIA_VIEW"), tourId, filter, studentId, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<MediaItemResponse> getTourTimeline(
            UUID actorId,
            Set<String> authorities,
            UUID tourId,
            MediaTimelineFilter filter,
            UUID studentId,
            String studentName,
            Pageable pageable) {
        accessPolicyService.assertCanViewTourMedia(actorId, authorities, tourId);
        MediaTimelineFilter effectiveFilter = filter == null ? MediaTimelineFilter.ALL : filter;
        List<MediaStatus> visibleStatuses = List.of(MediaStatus.APPROVED);
        String normalizedStudentName = normalizeStudentName(studentName);

        Page<TourMedia> page = switch (effectiveFilter) {
            case PHOTOS -> tourMediaRepository.findByTourIdAndMediaTypeAndStatusIn(
                    tourId,
                    MediaType.IMAGE,
                    visibleStatuses,
                    pageable);
            case VIDEOS -> tourMediaRepository.findByTourIdAndMediaTypeAndStatusIn(
                    tourId,
                    MediaType.VIDEO,
                    visibleStatuses,
                    pageable);
            case MY_CHILD -> {
                accessPolicyService.assertCanViewChildMedia(actorId, authorities, tourId, studentId, normalizedStudentName);
                if (studentId != null) {
                    yield tourMediaRepository.findVisibleMediaForStudent(
                            tourId,
                            studentId,
                            visibleStatuses,
                            matchThreshold,
                            pageable);
                }
                yield tourMediaRepository.findVisibleMediaForStudentName(
                        tourId,
                        normalizedStudentName,
                        visibleStatuses,
                        matchThreshold,
                        pageable);
            }
            case ALL -> tourMediaRepository.findByTourIdAndStatusIn(tourId, visibleStatuses, pageable);
        };

        return page.map(this::toItemResponse);
    }

    @Transactional(readOnly = true)
    public Page<MediaItemResponse> getReviewQueue(UUID actorId, UUID tourId, Pageable pageable) {
        return getReviewQueue(actorId, Set.of("MEDIA_MODERATE"), tourId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<MediaItemResponse> getReviewQueue(UUID actorId, Set<String> authorities, UUID tourId, Pageable pageable) {
        accessPolicyService.assertCanModerate(actorId, authorities);
        Page<TourMedia> page = tourId == null
                ? tourMediaRepository.findByStatus(MediaStatus.PENDING_REVIEW, pageable)
                : tourMediaRepository.findByTourIdAndStatus(tourId, MediaStatus.PENDING_REVIEW, pageable);
        return page.map(this::toItemResponse);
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
        return toItemResponse(media);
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

        // --- Kafka: publish media.events ---
        kafkaEventPublisher.publishMediaEvent(
                "APPROVE".equals(request.decision()) ? "MEDIA_APPROVED" : "MEDIA_REJECTED",
                MediaEventPayload.builder()
                        .mediaId(mediaId)
                        .tourId(saved.getTourId())
                        .status(saved.getStatus().name())
                        .moderationDecision(request.decision())
                        .rejectionReason(saved.getRejectionReason())
                        .build());

        return toItemResponse(saved);
    }

    @Transactional
    public MediaItemResponse retryFaceProcessing(UUID actorId, Set<String> authorities, UUID mediaId) {
        accessPolicyService.assertCanModerate(actorId, authorities);
        TourMedia media = findMedia(mediaId);
        if (media.getMediaType() != MediaType.IMAGE) {
            throw new AppException("MED-019", "Only image media can be processed by InsightFace", HttpStatus.CONFLICT);
        }

        byte[] bytes;
        try {
            bytes = mediaStorageService.download(media.getDocumentMetadataId());
        } catch (RuntimeException exception) {
            throw new AppException("MED-020", "Unable to reload media file for face processing", HttpStatus.BAD_GATEWAY);
        }

        mediaFaceMatchRepository.deleteByMedia_Id(media.getId());
        media.getFaceMatches().clear();
        media.setFaceProcessingStatus(FaceProcessingStatus.PROCESSING);
        media.setFaceProcessingError(null);
        TourMedia saved = tourMediaRepository.save(media);

        processFaces(saved, bytes, "media-" + mediaId + ".jpg");
        recordAudit(saved.getId(), actorId, "RETRY_FACE_PROCESSING", "Retried InsightFace processing");
        List<MediaFaceMatch> matches = mediaFaceMatchRepository.findByMedia_IdOrderByConfidenceDesc(saved.getId());

        kafkaEventPublisher.publishMediaEvent("FACE_MATCH_COMPLETED",
                MediaEventPayload.builder()
                        .mediaId(saved.getId())
                        .tourId(saved.getTourId())
                        .mediaType(saved.getMediaType().name())
                        .status(saved.getStatus().name())
                        .faceProcessingStatus(saved.getFaceProcessingStatus().name())
                        .detectedFaceCount(matches.size())
                        .build());

        return mapper.toItemResponse(saved, mediaStorageService.generatePresignedGetUrl(saved.getDocumentMetadataId()), matches);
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
        return toItemResponse(saved);
    }

    @Transactional
    public MediaItemResponse deleteByPolicy(UUID actorId, Set<String> authorities, UUID mediaId, PolicyMediaActionRequest request) {
        accessPolicyService.assertCanDeleteByPolicy(actorId, authorities);
        requirePolicyReason(request);
        TourMedia media = findMedia(mediaId);

        media.setStatus(MediaStatus.DELETED);
        media.setRejectionReason(request.reason());
        media.setReviewedAt(Instant.now());
        media.setReviewedByAccountId(actorId);
        TourMedia saved = tourMediaRepository.save(media);

        recordAudit(saved.getId(), actorId, "DELETE_BY_POLICY", request.reason());
        publishPolicyEvent("MEDIA_DELETED_BY_POLICY", saved, request.reason());
        return toItemResponse(saved);
    }

    private void processFaces(TourMedia media, byte[] bytes, String filename) {
        Timer.Sample timerSample = mediaMetrics.startFaceProcessingTimer();
        try {
            InsightFaceRecognitionResponse response = insightFaceClient.recognize(bytes, filename, media.getTourId());
            for (InsightFaceRecognitionResponse.DetectedFace detectedFace : response.safeFaces()) {
                MediaFaceMatch faceMatch = toEntity(detectedFace);
                media.addFaceMatch(faceMatch);
                // --- Prometheus: per-match status counter ---
                mediaMetrics.incrementFaceMatch(faceMatch.getMatchStatus().name());
            }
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

    private MediaFaceMatch toEntity(InsightFaceRecognitionResponse.DetectedFace detectedFace) {
        BigDecimal confidence = detectedFace.confidence() == null ? BigDecimal.ZERO : detectedFace.confidence();
        MediaFaceMatch match = new MediaFaceMatch();
        match.setStudentId(detectedFace.studentId());
        match.setStudentDisplayName(detectedFace.studentDisplayName());
        match.setConfidence(confidence);
        match.setBoundingBox(detectedFace.boundingBox());
        match.setProvider("InsightFace");
        match.setProviderFaceId(detectedFace.providerFaceId());
        if (detectedFace.studentId() == null) {
            match.setMatchStatus(FaceMatchStatus.UNKNOWN);
        } else if (confidence.compareTo(matchThreshold) >= 0) {
            match.setMatchStatus(FaceMatchStatus.MATCHED);
        } else {
            match.setMatchStatus(FaceMatchStatus.LOW_CONFIDENCE);
        }
        return match;
    }

    private MediaItemResponse toItemResponse(TourMedia media) {
        String url = mediaStorageService.generatePresignedGetUrl(media.getDocumentMetadataId());
        List<MediaFaceMatch> matches = mediaFaceMatchRepository.findByMedia_IdOrderByConfidenceDesc(media.getId());
        return mapper.toItemResponse(media, url, matches);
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
        resolveMediaType(file.getContentType());
    }

    private void validateCaption(String caption) {
        if (caption != null && caption.length() > 500) {
            throw new AppException("MED-016", "Caption must not exceed 500 characters", HttpStatus.BAD_REQUEST);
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
        MediaAuditEvent event = new MediaAuditEvent();
        event.setMediaId(mediaId);
        event.setActorAccountId(actorId);
        event.setAction(action);
        event.setDetail(detail);
        mediaAuditEventRepository.save(event);
    }

    private void publishPolicyEvent(String eventType, TourMedia media, String reason) {
        kafkaEventPublisher.publishMediaEvent(eventType,
                MediaEventPayload.builder()
                        .mediaId(media.getId())
                        .tourId(media.getTourId())
                        .status(media.getStatus().name())
                        .rejectionReason(reason)
                        .build());
    }
}
