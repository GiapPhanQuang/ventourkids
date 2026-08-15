package com.ventourkids.features.media.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.facevector.dto.FaceSearchResult;
import com.ventourkids.features.facevector.service.FaceVectorService;
import com.ventourkids.features.media.dto.InsightFaceEmbeddingResponse;
import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.dto.MediaTimelineFilter;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.entity.FaceMatchStatus;
import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.identity.entity.AuditLog;
import com.ventourkids.features.media.dto.ModerateMediaRequest;
import com.ventourkids.features.media.dto.PolicyMediaActionRequest;
import com.ventourkids.features.media.entity.MediaFaceMatch;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;
import com.ventourkids.features.media.entity.TourMedia;
import com.ventourkids.features.media.mapper.TourMediaMapper;
import com.ventourkids.features.identity.repository.AuditLogRepository;
import com.ventourkids.features.identity.repository.DocumentMetadataRepository;
import com.ventourkids.features.identity.service.SchoolTourAccessService;
import com.ventourkids.features.media.repository.MediaFaceMatchRepository;
import com.ventourkids.features.media.repository.TourMediaRepository;
import com.ventourkids.features.notification.service.NotificationService;
import com.ventourkids.integration.kafka.KafkaEventPublisher;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TourMediaServiceTest {
    private final TourMediaRepository tourMediaRepository = mock(TourMediaRepository.class);
    private final MediaFaceMatchRepository mediaFaceMatchRepository = mock(MediaFaceMatchRepository.class);
    private final AuditLogRepository auditLogRepository = mock(AuditLogRepository.class);
    private final DocumentMetadataRepository documentMetadataRepository = mock(DocumentMetadataRepository.class);
    private final MediaStorageService mediaStorageService = mock(MediaStorageService.class);
    private final InsightFaceClient insightFaceClient = mock(InsightFaceClient.class);
    private final FaceVectorService faceVectorService = mock(FaceVectorService.class);
    private final KafkaEventPublisher kafkaEventPublisher = mock(KafkaEventPublisher.class);
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final com.ventourkids.common.identity.AccountDisplayNameResolver accountDisplayNameResolver =
            mock(com.ventourkids.common.identity.AccountDisplayNameResolver.class);
    private final com.ventourkids.features.roster.service.RosterStudentNameResolver rosterStudentNameResolver =
            mock(com.ventourkids.features.roster.service.RosterStudentNameResolver.class);
    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();
    private TourMediaService service;
    private TourMediaService serviceWithKafka;
    private final AtomicReference<TourMedia> savedMedia = new AtomicReference<>();
    private final List<MediaFaceMatch> savedFaceMatches = new ArrayList<>();

    private TourMediaService buildService(boolean kafkaEnabled) {
        return new TourMediaService(
                tourMediaRepository,
                mediaFaceMatchRepository,
                auditLogRepository,
                documentMetadataRepository,
                mediaStorageService,
                insightFaceClient,
                faceVectorService,
                new MediaAccessPolicyService(mock(SchoolTourAccessService.class)),
                new TourMediaMapper(),
                new BigDecimal("0.72"),
                new BigDecimal("0.45"),
                kafkaEventPublisher,
                new MediaMetrics(meterRegistry),
                jdbcTemplate,
                notificationService,
                kafkaEnabled,
                true,
                accountDisplayNameResolver,
                rosterStudentNameResolver,
                null);
    }

    @BeforeEach
    void setUp() {
        savedFaceMatches.clear();
        // Kafka tắt: xử lý khuôn mặt chạy inline (shouldProcessImageInline) — mặc định cho hầu hết test.
        service = buildService(false);
        // Kafka bật: publishMediaEvent/publishSearchOutbox thoát sớm khi tắt Kafka, nên các test
        // assert sự kiện media phải dùng instance này.
        serviceWithKafka = buildService(true);

        when(tourMediaRepository.save(any(TourMedia.class))).thenAnswer(invocation -> {
            TourMedia media = invocation.getArgument(0);
            if (media.getId() == null) {
                media.setId(UUID.randomUUID());
            }
            savedMedia.set(media);
            return media;
        });
        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(tourMediaRepository.findById(any(UUID.class))).thenAnswer(invocation -> {
            UUID mediaId = invocation.getArgument(0);
            TourMedia media = savedMedia.get();
            return media != null && mediaId.equals(media.getId()) ? Optional.of(media) : Optional.empty();
        });
        when(jdbcTemplate.queryForObject(anyString(), eq(String.class), any(UUID.class)))
                .thenReturn("IN_PROGRESS");
        when(mediaFaceMatchRepository.save(any(MediaFaceMatch.class))).thenAnswer(invocation -> {
            MediaFaceMatch match = invocation.getArgument(0);
            if (match.getId() == null) {
                match.setId(UUID.randomUUID());
            }
            savedFaceMatches.add(match);
            return match;
        });
        when(mediaFaceMatchRepository.findByMediaId(any(UUID.class))).thenAnswer(invocation -> {
            UUID mediaId = invocation.getArgument(0);
            return savedFaceMatches.stream()
                    .filter(match -> mediaId.equals(match.getMediaId()))
                    .toList();
        });
        when(mediaFaceMatchRepository.countByMediaId(any(UUID.class))).thenAnswer(invocation -> {
            UUID mediaId = invocation.getArgument(0);
            return savedFaceMatches.stream()
                    .filter(match -> mediaId.equals(match.getMediaId()))
                    .count();
        });
        doAnswer(invocation -> {
            UUID mediaId = invocation.getArgument(0);
            savedFaceMatches.removeIf(match -> mediaId.equals(match.getMediaId()));
            return null;
        }).when(mediaFaceMatchRepository).deleteByMediaId(any(UUID.class));
    }

    @Test
    void uploadBatchGivesEveryFileTheSameGroupIdSoClientCanShowOnePost() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        List<TourMedia> saved = new ArrayList<>();
        when(tourMediaRepository.save(any(TourMedia.class))).thenAnswer(invocation -> {
            TourMedia media = invocation.getArgument(0);
            if (media.getId() == null) {
                media.setId(UUID.randomUUID());
            }
            savedMedia.set(media);
            if (saved.stream().noneMatch(existing -> existing.getId().equals(media.getId()))) {
                saved.add(media);
            }
            return media;
        });
        when(mediaStorageService.uploadTourMedia(any(byte[].class), anyString(), anyString(), eq(tourId)))
                .thenAnswer(invocation -> {
                    DocumentMetadata metadata = new DocumentMetadata();
                    metadata.setId(UUID.randomUUID());
                    metadata.setObjectKey("tour-media/" + tourId + "/file.jpg");
                    metadata.setMimeType("image/jpeg");
                    return metadata;
                });

        service.uploadBatchAsAccompanyingParent(
                actorId,
                "PARENT",
                Set.of("MEDIA_UPLOAD"),
                tourId,
                null,
                null,
                null,
                "Buổi sáng ở Đà Lạt",
                List.of(
                        new MockMultipartFile("files", "a.jpg", "image/jpeg", "a".getBytes()),
                        new MockMultipartFile("files", "b.jpg", "image/jpeg", "b".getBytes()),
                        new MockMultipartFile("files", "c.mp4", "video/mp4", "c".getBytes())));

        assertThat(saved).hasSize(3);
        assertThat(saved).allSatisfy(media -> assertThat(media.getGroupId()).isNotNull());
        assertThat(saved.stream().map(TourMedia::getGroupId).distinct())
                .as("cả lô phải chung một group_id thì client mới gom thành một bài đăng")
                .hasSize(1);
    }

    @Test
    void uploadBatchKeepsGroupIdSuppliedByClient() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID clientGroupId = UUID.randomUUID();
        List<TourMedia> saved = new ArrayList<>();
        when(tourMediaRepository.save(any(TourMedia.class))).thenAnswer(invocation -> {
            TourMedia media = invocation.getArgument(0);
            if (media.getId() == null) {
                media.setId(UUID.randomUUID());
            }
            savedMedia.set(media);
            if (saved.stream().noneMatch(existing -> existing.getId().equals(media.getId()))) {
                saved.add(media);
            }
            return media;
        });
        when(mediaStorageService.uploadTourMedia(any(byte[].class), anyString(), anyString(), eq(tourId)))
                .thenAnswer(invocation -> {
                    DocumentMetadata metadata = new DocumentMetadata();
                    metadata.setId(UUID.randomUUID());
                    metadata.setObjectKey("tour-media/" + tourId + "/file.jpg");
                    metadata.setMimeType("image/jpeg");
                    return metadata;
                });

        service.uploadBatchAsAccompanyingParent(
                actorId,
                "PARENT",
                Set.of("MEDIA_UPLOAD"),
                tourId,
                null,
                null,
                clientGroupId,
                null,
                List.of(new MockMultipartFile("files", "a.jpg", "image/jpeg", "a".getBytes())));

        assertThat(saved).singleElement()
                .extracting(TourMedia::getGroupId)
                .isEqualTo(clientGroupId);
    }

    @Test
    void uploadImageClassifiesStudentFaceWithInsightFace() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "class-a.jpg",
                "image/jpeg",
                "fake-image".getBytes());
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(UUID.randomUUID());
        metadata.setObjectKey("tour-media/" + tourId + "/class-a.jpg");
        metadata.setMimeType("image/jpeg");
        metadata.setOriginalFilename("class-a.jpg");

        when(mediaStorageService.uploadTourMedia(any(byte[].class), eq("class-a.jpg"), eq("image/jpeg"), eq(tourId)))
                .thenReturn(metadata);
        when(documentMetadataRepository.findById(metadata.getId())).thenReturn(Optional.of(metadata));
        when(mediaStorageService.download(metadata.getId())).thenReturn("fake-image".getBytes());
        when(insightFaceClient.embed(any(byte[].class), anyString()))
                .thenReturn(new InsightFaceEmbeddingResponse(List.of(
                        new InsightFaceEmbeddingResponse.DetectedFace(
                                "{\"x\":10,\"y\":20,\"w\":80,\"h\":80}",
                                "face-1",
                                List.of(0.1)))));
        when(faceVectorService.findBestTourMediaMatch(eq(tourId), eq(groupId), any(), eq(new BigDecimal("0.45"))))
                .thenReturn(Optional.of(new FaceSearchResult(
                        studentId,
                        studentId,
                        UUID.randomUUID(),
                        null,
                        null,
                        new BigDecimal("0.91"),
                        new BigDecimal("0.09"))));
        when(faceVectorService.lookupRosterStudentDisplayName(studentId)).thenReturn("Nguyen An");

        MediaUploadResponse response = service.uploadAsAccompanyingParent(
                actorId,
                "PARENT",
                tourId,
                null,
                null,
                groupId,
                "Morning activity",
                file);

        assertThat(response.mediaType()).isEqualTo(MediaType.IMAGE);
        // Không còn duyệt trước khi hiển thị: media lên là APPROVED ngay.
        assertThat(savedMedia.get().getStatus()).isEqualTo(MediaStatus.APPROVED);
        assertThat(response.faceProcessingStatus()).isEqualTo(FaceProcessingStatus.COMPLETED);
        assertThat(response.detectedFaceCount()).isEqualTo(1);
        assertThat(response.faceMatches().get(0).studentId()).isEqualTo(studentId);
        assertThat(response.faceMatches().get(0).matchStatus()).isEqualTo(FaceMatchStatus.MATCHED);
        verify(insightFaceClient).embed(any(byte[].class), anyString());
        verify(faceVectorService).findBestTourMediaMatch(eq(tourId), eq(groupId), any(), eq(new BigDecimal("0.45")));
    }

    @Test
    void uploadRejectsWhenOperationPlanCompleted() {
        UUID tourId = UUID.randomUUID();
        when(jdbcTemplate.queryForObject(anyString(), eq(String.class), eq(tourId)))
                .thenReturn("COMPLETED");
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "late.jpg",
                "image/jpeg",
                "fake-image".getBytes());

        assertThatThrownBy(() -> service.uploadAsAccompanyingParent(
                UUID.randomUUID(),
                "TOUR_GUIDE",
                tourId,
                null,
                null,
                null,
                null,
                file))
                .isInstanceOf(AppException.class)
                .hasMessage("Cannot upload media after the tour is completed");

        verify(mediaStorageService, never()).uploadTourMedia(any(byte[].class), anyString(), anyString(), any(UUID.class));
    }

    @Test
    void uploadRejectsUnsupportedMediaType() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "notes.txt",
                "text/plain",
                "not media".getBytes());

        assertThatThrownBy(() -> service.uploadAsAccompanyingParent(
                UUID.randomUUID(),
                "PARENT",
                UUID.randomUUID(),
                null,
                null,
                null,
                null,
                file))
                .isInstanceOf(AppException.class)
                .hasMessage("Unsupported media type");
    }

    @Test
    void uploadRejectsEmptyFilePartitionBeforeStorage() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "empty.jpg",
                "image/jpeg",
                new byte[0]);

        assertThatThrownBy(() -> service.uploadAsAccompanyingParent(
                UUID.randomUUID(),
                "PARENT",
                UUID.randomUUID(),
                null,
                null,
                null,
                null,
                file))
                .isInstanceOf(AppException.class)
                .hasMessage("Media file is required");

        verify(mediaStorageService, never()).uploadTourMedia(any(byte[].class), anyString(), anyString(), any(UUID.class));
    }

    @Test
    void uploadAcceptsCaptionAtFiveHundredCharactersForVideoAndSkipsFaceRecognition() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        String caption = "x".repeat(500);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "tour.mp4",
                "video/mp4",
                "fake-video".getBytes());
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(UUID.randomUUID());
        when(mediaStorageService.uploadTourMedia(any(byte[].class), eq("tour.mp4"), eq("video/mp4"), eq(tourId)))
                .thenReturn(metadata);

        MediaUploadResponse response = service.uploadAsAccompanyingParent(
                actorId,
                "PARENT",
                tourId,
                null,
                null,
                null,
                caption,
                file);

        assertThat(response.mediaType()).isEqualTo(MediaType.VIDEO);
        assertThat(response.faceProcessingStatus()).isEqualTo(FaceProcessingStatus.NOT_REQUIRED);
        assertThat(response.detectedFaceCount()).isZero();
        assertThat(savedMedia.get().getCaption()).hasSize(500);
        verify(insightFaceClient, never()).embed(any(byte[].class), anyString());
    }

    @Test
    void uploadRejectsCaptionBeyondFiveHundredCharactersBoundary() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "tour.mp4",
                "video/mp4",
                "fake-video".getBytes());

        assertThatThrownBy(() -> service.uploadAsAccompanyingParent(
                UUID.randomUUID(),
                "PARENT",
                UUID.randomUUID(),
                null,
                null,
                null,
                "x".repeat(501),
                file))
                .isInstanceOf(AppException.class)
                .hasMessage("Caption must not exceed 500 characters");
    }

    @Test
    void rejectModerationRequiresReason() {
        assertThatThrownBy(() -> service.moderate(
                UUID.randomUUID(),
                UUID.randomUUID(),
                new ModerateMediaRequest("REJECT", " ")))
                .isInstanceOf(AppException.class)
                .hasMessage("Rejection reason is required");
    }

    @Test
    void moderationRejectsAlreadyReviewedMedia() {
        UUID mediaId = UUID.randomUUID();
        TourMedia media = sampleMedia(mediaId);
        media.setStatus(MediaStatus.APPROVED);
        when(tourMediaRepository.findById(mediaId)).thenReturn(Optional.of(media));

        assertThatThrownBy(() -> service.moderate(
                UUID.randomUUID(),
                mediaId,
                new ModerateMediaRequest("APPROVE", null)))
                .isInstanceOf(AppException.class)
                .hasMessage("Only pending media can be moderated");
    }

    @Test
    void moderateApproveBranchClearsReasonAndPublishesApprovedEvent() {
        UUID actorId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        TourMedia media = sampleMedia(mediaId);
        media.setRejectionReason("Old reason");
        when(tourMediaRepository.findById(mediaId)).thenReturn(Optional.of(media));
        when(mediaStorageService.generatePresignedGetUrl(media.getDocumentMetadataId()))
                .thenReturn("https://cdn.example/media.jpg");

        MediaItemResponse response = serviceWithKafka.moderate(
                actorId,
                Set.of("MEDIA_MODERATE"),
                mediaId,
                new ModerateMediaRequest("APPROVE", null));

        assertThat(response.status()).isEqualTo(MediaStatus.APPROVED);
        assertThat(savedMedia.get().getStatus()).isEqualTo(MediaStatus.APPROVED);
        assertThat(savedMedia.get().getRejectionReason()).isNull();
        assertThat(savedMedia.get().getReviewedAt()).isNotNull();
        assertThat(savedMedia.get().getReviewedByAccountId()).isEqualTo(actorId);
        verify(kafkaEventPublisher).publishMediaEvent(eq("MEDIA_APPROVED"), any());
    }

    @Test
    void myChildTimelineCanSearchByStudentName() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(0, 20);
        when(tourMediaRepository.findVisibleMediaForStudentName(
                eq(tourId),
                eq("nguyen"),
                isNull(),
                isNull(),
                eq(checkpointId),
                any(),
                eq(new BigDecimal("0.72")),
                eq(pageable)))
                .thenReturn(Page.empty(pageable));

        service.getTourTimeline(
                actorId,
                Set.of("MEDIA_VIEW", "MEDIA_SEARCH_ALL_STUDENTS"),
                tourId,
                MediaTimelineFilter.MY_CHILD,
                null,
                " Nguyen ",
                null,
                checkpointId,
                pageable);

        verify(tourMediaRepository).findVisibleMediaForStudentName(
                eq(tourId),
                eq("nguyen"),
                isNull(),
                isNull(),
                eq(checkpointId),
                any(),
                eq(new BigDecimal("0.72")),
                eq(pageable));
    }

    @Test
    void myChildTimelineForSearchAllStudentsActor() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(0, 20);
        when(tourMediaRepository.findVisibleMediaForStudent(
                eq(tourId), eq(studentId), isNull(), isNull(), isNull(), any(),
                eq(new BigDecimal("0.72")), eq(pageable)))
                .thenReturn(Page.empty(pageable));

        service.getTourTimeline(
                actorId,
                Set.of("MEDIA_VIEW", "MEDIA_SEARCH_ALL_STUDENTS"),
                tourId,
                MediaTimelineFilter.MY_CHILD,
                studentId,
                null,
                null,
                null,
                pageable);

        verify(tourMediaRepository).findVisibleMediaForStudent(
                eq(tourId), eq(studentId), isNull(), isNull(), isNull(), any(),
                eq(new BigDecimal("0.72")), eq(pageable));
    }

    @Test
    void myChildTimelineAllowsParentWithoutMediaConsent() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID linkedStudentId = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(0, 20);
        when(jdbcTemplate.queryForList(anyString(), eq(UUID.class), any(), any(), any()))
                .thenReturn(List.of(linkedStudentId));
        when(tourMediaRepository.findVisibleMediaForStudent(
                eq(tourId), eq(linkedStudentId), isNull(), isNull(), isNull(), any(),
                eq(new BigDecimal("0.72")), eq(pageable)))
                .thenReturn(Page.empty(pageable));

        service.getTourTimeline(
                actorId,
                Set.of("MEDIA_VIEW"),
                tourId,
                MediaTimelineFilter.MY_CHILD,
                linkedStudentId,
                null,
                null,
                null,
                pageable);

        verify(tourMediaRepository).findVisibleMediaForStudent(
                eq(tourId), eq(linkedStudentId), isNull(), isNull(), isNull(), any(),
                eq(new BigDecimal("0.72")), eq(pageable));
    }

    @Test
    void myChildTimelineRejectsNameSearchWithoutSearchAllStudents() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(0, 20);

        assertThatThrownBy(() -> service.getTourTimeline(
                actorId,
                Set.of("MEDIA_VIEW"),
                tourId,
                MediaTimelineFilter.MY_CHILD,
                null,
                "Nguyen",
                null,
                null,
                pageable))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("own child");

        verify(tourMediaRepository, never()).findVisibleMediaForStudentName(
                any(), anyString(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void myChildTimelineRejectsStudentThatIsNotALinkedChild() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID otherStudentId = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(0, 20);
        when(jdbcTemplate.queryForList(anyString(), eq(UUID.class), any(), any(), any()))
                .thenReturn(List.of(UUID.randomUUID()));

        assertThatThrownBy(() -> service.getTourTimeline(
                actorId,
                Set.of("MEDIA_VIEW"),
                tourId,
                MediaTimelineFilter.MY_CHILD,
                otherStudentId,
                null,
                null,
                null,
                pageable))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("own child");
    }

    @Test
    void myChildTimelineResolvesTheSingleLinkedChildForAParent() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID linkedStudentId = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(0, 20);
        when(jdbcTemplate.queryForList(anyString(), eq(UUID.class), any(), any(), any()))
                .thenReturn(List.of(linkedStudentId));
        when(tourMediaRepository.findVisibleMediaForStudent(
                eq(tourId), eq(linkedStudentId), isNull(), isNull(), isNull(), any(),
                eq(new BigDecimal("0.72")), eq(pageable)))
                .thenReturn(Page.empty(pageable));

        service.getTourTimeline(
                actorId,
                Set.of("MEDIA_VIEW"),
                tourId,
                MediaTimelineFilter.MY_CHILD,
                null,
                "Bat ky ten nao",
                null,
                null,
                pageable);

        verify(tourMediaRepository).findVisibleMediaForStudent(
                eq(tourId), eq(linkedStudentId), isNull(), isNull(), isNull(), any(),
                eq(new BigDecimal("0.72")), eq(pageable));
    }

    @Test
    void hideByPolicyMarksMediaHiddenAndAuditsReason() {
        UUID actorId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        TourMedia media = sampleMedia(mediaId);
        when(tourMediaRepository.findById(mediaId)).thenReturn(Optional.of(media));
        when(mediaStorageService.generatePresignedGetUrl(media.getDocumentMetadataId()))
                .thenReturn("https://cdn.example/media.jpg");

        MediaItemResponse response = serviceWithKafka.hideByPolicy(
                actorId,
                Set.of("MEDIA_MODERATE"),
                mediaId,
                new PolicyMediaActionRequest("Privacy request"));

        assertThat(response.status()).isEqualTo(MediaStatus.HIDDEN);
        assertThat(savedMedia.get().getStatus()).isEqualTo(MediaStatus.HIDDEN);
        assertThat(savedMedia.get().getRejectionReason()).isEqualTo("Privacy request");
        verify(auditLogRepository).save(any(AuditLog.class));
        verify(kafkaEventPublisher).publishMediaEvent(eq("MEDIA_HIDDEN"), any());
    }

    @Test
    void processUploadedMediaFacesClassifiesUnknownThresholdAndLowConfidenceMatches() {
        UUID mediaId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID matchedStudentId = UUID.randomUUID();
        UUID lowConfidenceStudentId = UUID.randomUUID();
        TourMedia media = sampleMedia(mediaId);
        media.setTourId(tourId);
        media.setGroupId(UUID.randomUUID());
        media.setFaceProcessingStatus(FaceProcessingStatus.PROCESSING);
        savedMedia.set(media);
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(media.getDocumentMetadataId());
        metadata.setObjectKey("tour-media/" + tourId + "/activity.jpg");
        metadata.setMimeType("image/jpeg");
        metadata.setOriginalFilename("activity.jpg");
        when(documentMetadataRepository.findById(media.getDocumentMetadataId())).thenReturn(Optional.of(metadata));
        when(mediaStorageService.download(media.getDocumentMetadataId())).thenReturn("image".getBytes());
        when(insightFaceClient.embed(any(byte[].class), anyString()))
                .thenReturn(new InsightFaceEmbeddingResponse(List.of(
                        new InsightFaceEmbeddingResponse.DetectedFace(
                                "{\"x\":1}",
                                "unknown-face",
                                List.of(0.1)),
                        new InsightFaceEmbeddingResponse.DetectedFace(
                                "{\"x\":2}",
                                "matched-face",
                                List.of(0.2)),
                        new InsightFaceEmbeddingResponse.DetectedFace(
                                "{\"x\":3}",
                                "low-face",
                                List.of(0.3)))));
        when(faceVectorService.findBestTourMediaMatch(eq(tourId), eq(media.getGroupId()), any(), eq(new BigDecimal("0.45"))))
                .thenReturn(
                        Optional.empty(),
                        Optional.of(new FaceSearchResult(
                                matchedStudentId,
                                matchedStudentId,
                                UUID.randomUUID(),
                                null,
                                null,
                                new BigDecimal("0.72"),
                                new BigDecimal("0.28"))),
                        Optional.of(new FaceSearchResult(
                                lowConfidenceStudentId,
                                lowConfidenceStudentId,
                                UUID.randomUUID(),
                                null,
                                null,
                                new BigDecimal("0.71"),
                                new BigDecimal("0.29"))));
        when(faceVectorService.lookupRosterStudentDisplayName(matchedStudentId)).thenReturn("Tran Match");
        when(faceVectorService.lookupRosterStudentDisplayName(lowConfidenceStudentId)).thenReturn("Tran Low");

        serviceWithKafka.processUploadedMediaFaces(mediaId);

        assertThat(savedMedia.get().getFaceProcessingStatus()).isEqualTo(FaceProcessingStatus.COMPLETED);
        assertThat(savedFaceMatches)
                .extracting(MediaFaceMatch::getMatchStatus)
                .containsExactly(
                        FaceMatchStatus.UNKNOWN,
                        FaceMatchStatus.MATCHED,
                        FaceMatchStatus.LOW_CONFIDENCE);
        assertThat(savedFaceMatches.get(1).getConfidence())
                .isEqualByComparingTo("0.72");
        verify(kafkaEventPublisher).publishMediaEvent(eq("MEDIA_FACE_PROCESSED"), any());
    }

    @Test
    void processUploadedMediaFacesSkipsImagesOutsideTourMediaPrefix() {
        UUID mediaId = UUID.randomUUID();
        TourMedia media = sampleMedia(mediaId);
        media.setFaceProcessingStatus(FaceProcessingStatus.PROCESSING);
        savedMedia.set(media);
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(media.getDocumentMetadataId());
        metadata.setObjectKey("blog-media/admin/post-cover.jpg");
        metadata.setMimeType("image/jpeg");
        metadata.setOriginalFilename("post-cover.jpg");
        when(documentMetadataRepository.findById(media.getDocumentMetadataId())).thenReturn(Optional.of(metadata));

        serviceWithKafka.processUploadedMediaFaces(mediaId);

        assertThat(savedMedia.get().getFaceProcessingStatus()).isEqualTo(FaceProcessingStatus.NOT_REQUIRED);
        assertThat(savedFaceMatches).isEmpty();
        verify(mediaStorageService, never()).download(media.getDocumentMetadataId());
        verify(insightFaceClient, never()).embed(any(byte[].class), anyString());
        verify(kafkaEventPublisher).publishMediaEvent(eq("MEDIA_FACE_PROCESSED"), any());
    }

    @Test
    void publishLivestreamRecordingCreatesApprovedVideoPost() {
        UUID tourId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID guideId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        DocumentMetadata metadata = new DocumentMetadata();
        metadata.setId(UUID.randomUUID());
        when(tourMediaRepository.findIdByLivestreamSessionId(sessionId.toString())).thenReturn(Optional.empty());
        when(mediaStorageService.registerExistingObject(anyString(), anyString(), anyString(), eq(0L)))
                .thenReturn(metadata);

        service.publishLivestreamRecording(
                tourId,
                sessionId,
                guideId,
                checkpointId,
                "Khám phá bảo tàng",
                "recordings/tour/vehicle/cp/clip.mp4",
                Instant.parse("2026-08-15T08:00:00Z"),
                "thumb-base64");

        TourMedia saved = savedMedia.get();
        assertThat(saved.getTourId()).isEqualTo(tourId);
        assertThat(saved.getCheckpointId()).isEqualTo(checkpointId);
        assertThat(saved.getUploaderAccountId()).isEqualTo(guideId);
        assertThat(saved.getMediaType()).isEqualTo(MediaType.VIDEO);
        assertThat(saved.getStatus()).isEqualTo(MediaStatus.APPROVED);
        assertThat(saved.getCaption()).isEqualTo("Khám phá bảo tàng");
        assertThat(saved.getInteractions().get("livestreamSessionId")).isEqualTo(sessionId.toString());
        assertThat(saved.getInteractions().get("thumbnailUrl")).isEqualTo("thumb-base64");
        verify(mediaStorageService).registerExistingObject(
                eq("recordings/tour/vehicle/cp/clip.mp4"),
                eq("clip.mp4"),
                eq("video/mp4"),
                eq(0L));
    }

    @Test
    void publishLivestreamRecordingIsIdempotent() {
        UUID sessionId = UUID.randomUUID();
        when(tourMediaRepository.findIdByLivestreamSessionId(sessionId.toString()))
                .thenReturn(Optional.of(UUID.randomUUID()));

        service.publishLivestreamRecording(
                UUID.randomUUID(),
                sessionId,
                UUID.randomUUID(),
                null,
                "Title",
                "recordings/clip.mp4",
                Instant.parse("2026-08-15T08:00:00Z"),
                null);

        verify(mediaStorageService, never()).registerExistingObject(anyString(), anyString(), anyString(), anyLong());
        verify(tourMediaRepository, never()).save(any(TourMedia.class));
    }

    private TourMedia sampleMedia(UUID mediaId) {
        TourMedia media = new TourMedia();
        media.setId(mediaId);
        media.setTourId(UUID.randomUUID());
        media.setUploaderAccountId(UUID.randomUUID());
        media.setUploaderRole("PARENT");
        media.setDocumentMetadataId(UUID.randomUUID());
        media.setMediaType(MediaType.IMAGE);
        media.setStatus(MediaStatus.PENDING_REVIEW);
        media.setFaceProcessingStatus(FaceProcessingStatus.COMPLETED);
        return media;
    }
}
