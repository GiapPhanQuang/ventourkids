package com.ventourkids.features.media.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.dto.InsightFaceRecognitionResponse;
import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.dto.MediaTimelineFilter;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.dto.ModerateMediaRequest;
import com.ventourkids.features.media.entity.FaceMatchStatus;
import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.media.entity.MediaAuditEvent;
import com.ventourkids.features.media.entity.MediaFaceMatch;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;
import com.ventourkids.features.media.entity.TourMedia;
import com.ventourkids.features.media.mapper.TourMediaMapper;
import com.ventourkids.features.media.repository.MediaAuditEventRepository;
import com.ventourkids.features.media.repository.MediaFaceMatchRepository;
import com.ventourkids.features.media.repository.TourMediaRepository;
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

    private final TourMediaRepository tourMediaRepository;
    private final MediaFaceMatchRepository mediaFaceMatchRepository;
    private final MediaAuditEventRepository mediaAuditEventRepository;
    private final MediaStorageService mediaStorageService;
    private final InsightFaceClient insightFaceClient;
    private final MediaAccessPolicyService accessPolicyService;
    private final TourMediaMapper mapper;
    private final BigDecimal matchThreshold;

    public TourMediaService(
            TourMediaRepository tourMediaRepository,
            MediaFaceMatchRepository mediaFaceMatchRepository,
            MediaAuditEventRepository mediaAuditEventRepository,
            MediaStorageService mediaStorageService,
            InsightFaceClient insightFaceClient,
            MediaAccessPolicyService accessPolicyService,
            TourMediaMapper mapper,
            @Value("${media.insightface.match-threshold:0.72}") BigDecimal matchThreshold) {
        this.tourMediaRepository = tourMediaRepository;
        this.mediaFaceMatchRepository = mediaFaceMatchRepository;
        this.mediaAuditEventRepository = mediaAuditEventRepository;
        this.mediaStorageService = mediaStorageService;
        this.insightFaceClient = insightFaceClient;
        this.accessPolicyService = accessPolicyService;
        this.mapper = mapper;
        this.matchThreshold = matchThreshold;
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
        accessPolicyService.assertCanUploadAsAccompanyingParent(actorId, tourId);
        validateUpload(file);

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
        return mapper.toUploadResponse(media, matches);
    }

    @Transactional(readOnly = true)
    public Page<MediaItemResponse> getTourTimeline(
            UUID actorId,
            UUID tourId,
            MediaTimelineFilter filter,
            UUID studentId,
            Pageable pageable) {
        accessPolicyService.assertCanViewTourMedia(actorId, tourId);
        MediaTimelineFilter effectiveFilter = filter == null ? MediaTimelineFilter.ALL : filter;
        List<MediaStatus> visibleStatuses = List.of(MediaStatus.APPROVED);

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
                accessPolicyService.assertCanViewChildMedia(actorId, tourId, studentId);
                yield tourMediaRepository.findVisibleMediaForStudent(
                        tourId,
                        studentId,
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
        accessPolicyService.assertCanModerate(actorId);
        Page<TourMedia> page = tourId == null
                ? tourMediaRepository.findByStatus(MediaStatus.PENDING_REVIEW, pageable)
                : tourMediaRepository.findByTourIdAndStatus(tourId, MediaStatus.PENDING_REVIEW, pageable);
        return page.map(this::toItemResponse);
    }

    @Transactional(readOnly = true)
    public MediaItemResponse getMedia(UUID actorId, UUID mediaId) {
        TourMedia media = findMedia(mediaId);
        accessPolicyService.assertCanViewTourMedia(actorId, media.getTourId());
        if (media.getStatus() != MediaStatus.APPROVED) {
            throw new AppException("MED-008", "Media item is not visible", HttpStatus.FORBIDDEN);
        }
        return toItemResponse(media);
    }

    @Transactional
    public MediaItemResponse moderate(UUID actorId, UUID mediaId, ModerateMediaRequest request) {
        accessPolicyService.assertCanModerate(actorId);
        TourMedia media = findMedia(mediaId);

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
        return toItemResponse(saved);
    }

    private void processFaces(TourMedia media, byte[] bytes, String filename) {
        try {
            InsightFaceRecognitionResponse response = insightFaceClient.recognize(bytes, filename, media.getTourId());
            for (InsightFaceRecognitionResponse.DetectedFace detectedFace : response.safeFaces()) {
                media.addFaceMatch(toEntity(detectedFace));
            }
            media.setFaceProcessingStatus(FaceProcessingStatus.COMPLETED);
            media.setFaceProcessingError(null);
        } catch (InsightFaceUnavailableException exception) {
            media.setFaceProcessingStatus(FaceProcessingStatus.FAILED);
            media.setFaceProcessingError(exception.getMessage());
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
        resolveMediaType(file.getContentType());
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
}
