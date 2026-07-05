package com.ventourkids.features.media.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.identity.entity.DocumentMetadata;
import com.ventourkids.features.media.dto.InsightFaceRecognitionResponse;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.entity.FaceMatchStatus;
import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.media.entity.MediaAuditEvent;
import com.ventourkids.features.media.entity.MediaType;
import com.ventourkids.features.media.entity.TourMedia;
import com.ventourkids.features.media.mapper.TourMediaMapper;
import com.ventourkids.features.media.repository.MediaAuditEventRepository;
import com.ventourkids.features.media.repository.MediaFaceMatchRepository;
import com.ventourkids.features.media.repository.TourMediaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
                new BigDecimal("0.72"));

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
    }

    @Test
    void uploadImageClassifiesStudentFaceWithInsightFace() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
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
        when(insightFaceClient.recognize(any(byte[].class), eq("class-a.jpg"), eq(tourId)))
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
                null,
                "Morning activity",
                file);

        assertThat(response.mediaType()).isEqualTo(MediaType.IMAGE);
        assertThat(response.faceProcessingStatus()).isEqualTo(FaceProcessingStatus.COMPLETED);
        assertThat(response.detectedFaceCount()).isEqualTo(1);
        assertThat(response.faceMatches().get(0).studentId()).isEqualTo(studentId);
        assertThat(response.faceMatches().get(0).matchStatus()).isEqualTo(FaceMatchStatus.MATCHED);
        verify(insightFaceClient).recognize(any(byte[].class), eq("class-a.jpg"), eq(tourId));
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
}
