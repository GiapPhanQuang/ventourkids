package com.ventourkids.features.media.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.dto.InsightFaceRecognitionResponse;
import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.dto.MediaTimelineFilter;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.entity.FaceMatchStatus;
import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.media.entity.MediaAuditEvent;
import com.ventourkids.features.media.dto.ModerateMediaRequest;
import com.ventourkids.features.media.dto.PolicyMediaActionRequest;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;
import com.ventourkids.features.media.entity.TourMedia;
import com.ventourkids.features.media.mapper.TourMediaMapper;
import com.ventourkids.features.media.repository.MediaAuditEventRepository;
import com.ventourkids.features.media.repository.MediaFaceMatchRepository;
import com.ventourkids.features.media.repository.TourMediaRepository;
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
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TourMediaServiceTest {
    private final TourMediaRepository tourMediaRepository = mock(TourMediaRepository.class);
    private final MediaFaceMatchRepository mediaFaceMatchRepository = mock(MediaFaceMatchRepository.class);
    private final MediaAuditEventRepository mediaAuditEventRepository = mock(MediaAuditEventRepository.class);
    private final MediaStorageService mediaStorageService = mock(MediaStorageService.class);
    private final InsightFaceClient insightFaceClient = mock(InsightFaceClient.class);
    private final KafkaEventPublisher kafkaEventPublisher = mock(KafkaEventPublisher.class);
    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();
    private TourMediaService service;
    private final AtomicReference<TourMedia> savedMedia = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        service = new TourMediaService(
                tourMediaRepository,
                mediaFaceMatchRepository,
                mediaAuditEventRepository,
                mediaStorageService,
                insightFaceClient,
                new MediaAccessPolicyService(),
                new TourMediaMapper(),
                new BigDecimal("0.72"),
                kafkaEventPublisher,
                new MediaMetrics(meterRegistry),
                jdbcTemplate,
                objectMapper,
                false);

        when(tourMediaRepository.save(any(TourMedia.class))).thenAnswer(invocation -> {
            TourMedia media = invocation.getArgument(0);
            if (media.getId() == null) {
                media.setId(UUID.randomUUID());
            }
            savedMedia.set(media);
            return media;
        });
        when(mediaAuditEventRepository.save(any(MediaAuditEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(mediaFaceMatchRepository.findByMedia_IdOrderByConfidenceDesc(any(UUID.class)))
                .thenAnswer(invocation -> savedMedia.get().getFaceMatches());
        when(tourMediaRepository.findById(any(UUID.class))).thenAnswer(invocation -> {
            UUID mediaId = invocation.getArgument(0);
            TourMedia media = savedMedia.get();
            return media != null && mediaId.equals(media.getId()) ? Optional.of(media) : Optional.empty();
        });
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

        when(mediaStorageService.uploadTourMedia(any(byte[].class), eq("class-a.jpg"), eq("image/jpeg"), eq(tourId)))
                .thenReturn(metadata);
        when(mediaStorageService.download(metadata.getId())).thenReturn("fake-image".getBytes());
        when(insightFaceClient.recognize(any(byte[].class), anyString(), eq(tourId), eq(groupId)))
                .thenReturn(new InsightFaceRecognitionResponse(List.of(
                        new InsightFaceRecognitionResponse.DetectedFace(
                                studentId,
                                "Nguyen An",
                                new BigDecimal("0.91"),
                                "{\"x\":10,\"y\":20,\"w\":80,\"h\":80}",
                                "face-1"))));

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
        assertThat(response.faceProcessingStatus()).isEqualTo(FaceProcessingStatus.COMPLETED);
        assertThat(response.detectedFaceCount()).isEqualTo(1);
        assertThat(response.faceMatches().get(0).studentId()).isEqualTo(studentId);
        assertThat(response.faceMatches().get(0).matchStatus()).isEqualTo(FaceMatchStatus.MATCHED);
        verify(insightFaceClient).recognize(any(byte[].class), anyString(), eq(tourId), eq(groupId));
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
    void myChildTimelineCanSearchByStudentName() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(0, 20);
        when(tourMediaRepository.findVisibleMediaForStudentName(
                eq(tourId),
                eq("nguyen"),
                any(),
                eq(new BigDecimal("0.72")),
                eq(pageable)))
                .thenReturn(Page.empty(pageable));

        service.getTourTimeline(
                actorId,
                Set.of("MEDIA_VIEW"),
                tourId,
                MediaTimelineFilter.MY_CHILD,
                null,
                " Nguyen ",
                pageable);

        verify(tourMediaRepository).findVisibleMediaForStudentName(
                eq(tourId),
                eq("nguyen"),
                any(),
                eq(new BigDecimal("0.72")),
                eq(pageable));
    }

    @Test
    void hideByPolicyMarksMediaHiddenAndAuditsReason() {
        UUID actorId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        TourMedia media = sampleMedia(mediaId);
        when(tourMediaRepository.findById(mediaId)).thenReturn(Optional.of(media));
        when(mediaStorageService.generatePresignedGetUrl(media.getDocumentMetadataId()))
                .thenReturn("https://cdn.example/media.jpg");

        MediaItemResponse response = service.hideByPolicy(
                actorId,
                Set.of("MEDIA_MODERATE"),
                mediaId,
                new PolicyMediaActionRequest("Privacy request"));

        assertThat(response.status()).isEqualTo(MediaStatus.HIDDEN);
        assertThat(savedMedia.get().getStatus()).isEqualTo(MediaStatus.HIDDEN);
        assertThat(savedMedia.get().getRejectionReason()).isEqualTo("Privacy request");
        verify(mediaAuditEventRepository).save(any(MediaAuditEvent.class));
        verify(kafkaEventPublisher).publishMediaEvent(eq("MEDIA_HIDDEN"), any());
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
