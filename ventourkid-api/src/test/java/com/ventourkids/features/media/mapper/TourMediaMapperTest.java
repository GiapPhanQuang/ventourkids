package com.ventourkids.features.media.mapper;

import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.entity.FaceMatchStatus;
import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.media.entity.MediaFaceMatch;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;
import com.ventourkids.features.media.entity.TourMedia;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TourMediaMapperTest {
    private final TourMediaMapper mapper = new TourMediaMapper();

    @Test
    void toItemResponseMapsMediaAndDetectedStudentFace() {
        UUID mediaId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        TourMedia media = sampleMedia(mediaId, tourId, documentId);
        MediaFaceMatch match = sampleMatch(studentId);

        MediaItemResponse response = mapper.toItemResponse(
                media,
                "https://cdn.example/tour-media/class-a.jpg",
                List.of(match));

        assertThat(response.id()).isEqualTo(mediaId);
        assertThat(response.tourId()).isEqualTo(tourId);
        assertThat(response.documentMetadataId()).isEqualTo(documentId);
        assertThat(response.fileUrl()).isEqualTo("https://cdn.example/tour-media/class-a.jpg");
        assertThat(response.faceProcessingStatus()).isEqualTo(FaceProcessingStatus.COMPLETED);
        assertThat(response.faceMatches()).hasSize(1);
        assertThat(response.faceMatches().get(0).studentId()).isEqualTo(studentId);
        assertThat(response.faceMatches().get(0).studentDisplayName()).isEqualTo("Tran Thi Binh");
        assertThat(response.faceMatches().get(0).matchStatus()).isEqualTo(FaceMatchStatus.MATCHED);
        assertThat(response.thumbnailUrl()).isNull();
    }

    @Test
    void toItemResponseExposesLivestreamThumbnail() {
        TourMedia media = sampleMedia(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        media.setMediaType(MediaType.VIDEO);
        media.getInteractions().put("livestreamSessionId", UUID.randomUUID().toString());
        media.getInteractions().put("thumbnailUrl", "abc123thumb");

        MediaItemResponse response = mapper.toItemResponse(media, "https://cdn.example/vod.mp4", List.of());

        assertThat(response.thumbnailUrl()).isEqualTo("abc123thumb");
        assertThat(response.livestreamSessionId()).isNotNull();
    }

    @Test
    void toUploadResponseReturnsEmptyFaceListWhenRecognitionHasNoMatches() {
        TourMedia media = sampleMedia(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        MediaUploadResponse response = mapper.toUploadResponse(media, null);

        assertThat(response.detectedFaceCount()).isZero();
        assertThat(response.faceMatches()).isEmpty();
    }

    private TourMedia sampleMedia(UUID mediaId, UUID tourId, UUID documentId) {
        TourMedia media = new TourMedia();
        media.setId(mediaId);
        media.setTourId(tourId);
        media.setUploaderAccountId(UUID.randomUUID());
        media.setUploaderRole("PARENT");
        media.setDocumentMetadataId(documentId);
        media.setMediaType(MediaType.IMAGE);
        media.setStatus(MediaStatus.PENDING_REVIEW);
        media.setFaceProcessingStatus(FaceProcessingStatus.COMPLETED);
        media.setCaption("Class A at checkpoint");
        return media;
    }

    private MediaFaceMatch sampleMatch(UUID studentId) {
        MediaFaceMatch match = new MediaFaceMatch();
        match.setId(UUID.randomUUID());
        match.setStudentId(studentId);
        match.setStudentDisplayName("Tran Thi Binh");
        match.setConfidence(new BigDecimal("0.93"));
        match.setBoundingBox("{\"x\":12,\"y\":20,\"w\":80,\"h\":80}");
        match.setProvider("InsightFace");
        match.setMatchStatus(FaceMatchStatus.MATCHED);
        return match;
    }
}
