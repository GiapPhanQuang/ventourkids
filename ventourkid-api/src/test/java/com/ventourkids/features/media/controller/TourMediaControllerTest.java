package com.ventourkids.features.media.controller;

import com.ventourkids.common.api.ApiResponse;
import com.ventourkids.features.media.dto.MediaItemResponse;
import com.ventourkids.features.media.dto.MediaInteractionResponse;
import com.ventourkids.features.media.dto.MediaTimelineFilter;
import com.ventourkids.features.media.dto.MediaUploadResponse;
import com.ventourkids.features.media.dto.ModerateMediaRequest;
import com.ventourkids.features.media.dto.PolicyMediaActionRequest;
import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;
import com.ventourkids.features.media.service.TourMediaService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TourMediaControllerTest {
    private final TourMediaService tourMediaService = mock(TourMediaService.class);
    private final TourMediaController controller = new TourMediaController(tourMediaService);

    @Test
    void uploadAsAccompanyingParentDelegatesActorRoleAuthoritiesAndMultipartFile() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", "image/jpeg", "image".getBytes());
        MediaUploadResponse serviceResponse = new MediaUploadResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                MediaType.IMAGE,
                MediaStatus.PENDING_REVIEW,
                FaceProcessingStatus.PROCESSING,
                0,
                List.of());
        when(tourMediaService.uploadAsAccompanyingParent(
                eq(actorId),
                eq("PARENT"),
                eq(Set.of("ROLE_PARENT", "MEDIA_UPLOAD", "MEDIA_VIEW")),
                eq(tourId),
                eq(null),
                eq(null),
                eq(groupId),
                eq("Trip photo"),
                eq(file)))
                .thenReturn(serviceResponse);

        ApiResponse<MediaUploadResponse> response = controller.uploadAsAccompanyingParent(
                tourId,
                null,
                null,
                groupId,
                "Trip photo",
                file,
                authentication(actorId, "ROLE_PARENT", "MEDIA_UPLOAD", "MEDIA_VIEW"));

        assertThat(response.message()).isEqualTo("Media uploaded");
        assertThat(response.data()).isSameAs(serviceResponse);
        verify(tourMediaService).uploadAsAccompanyingParent(
                actorId,
                "PARENT",
                Set.of("ROLE_PARENT", "MEDIA_UPLOAD", "MEDIA_VIEW"),
                tourId,
                null,
                null,
                groupId,
                "Trip photo",
                file);
    }

    @Test
    void getTourTimelineDelegatesFilterStudentActivityAndPageable() {
        UUID actorId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID activityId = UUID.randomUUID();
        UUID checkpointId = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(0, 20);
        Page<MediaItemResponse> serviceResponse = new PageImpl<>(List.of(sampleItem()), pageable, 1);
        when(tourMediaService.getTourTimeline(
                actorId,
                Set.of("MEDIA_VIEW"),
                tourId,
                MediaTimelineFilter.MY_CHILD,
                studentId,
                " Nguyen ",
                activityId,
                checkpointId,
                pageable))
                .thenReturn(serviceResponse);

        ApiResponse<Page<MediaItemResponse>> response = controller.getTourTimeline(
                tourId,
                MediaTimelineFilter.MY_CHILD,
                studentId,
                " Nguyen ",
                activityId,
                checkpointId,
                pageable,
                authentication(actorId, "MEDIA_VIEW"));

        assertThat(response.message()).isEqualTo("Media timeline retrieved");
        assertThat(response.data().getTotalElements()).isEqualTo(1);
        verify(tourMediaService).getTourTimeline(
                actorId,
                Set.of("MEDIA_VIEW"),
                tourId,
                MediaTimelineFilter.MY_CHILD,
                studentId,
                " Nguyen ",
                activityId,
                checkpointId,
                pageable);
    }

    @Test
    void moderationAndPolicyEndpointsDelegateAuthorities() {
        UUID actorId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        MediaItemResponse item = sampleItem();
        when(tourMediaService.moderate(
                actorId,
                Set.of("MEDIA_MODERATE"),
                mediaId,
                new ModerateMediaRequest("APPROVE", null)))
                .thenReturn(item);
        when(tourMediaService.hideByPolicy(
                actorId,
                Set.of("MEDIA_MODERATE"),
                mediaId,
                new PolicyMediaActionRequest("Privacy request")))
                .thenReturn(item);
        when(tourMediaService.deleteByPolicy(
                actorId,
                Set.of("DATA_RETENTION_MANAGE"),
                mediaId,
                new PolicyMediaActionRequest("Retention expired")))
                .thenReturn(item);

        assertThat(controller.moderate(
                mediaId,
                new ModerateMediaRequest("APPROVE", null),
                authentication(actorId, "MEDIA_MODERATE")).message())
                .isEqualTo("Media moderation saved");
        assertThat(controller.hideByPolicy(
                mediaId,
                new PolicyMediaActionRequest("Privacy request"),
                authentication(actorId, "MEDIA_MODERATE")).message())
                .isEqualTo("Media hidden by policy");
        assertThat(controller.deleteByPolicy(
                mediaId,
                new PolicyMediaActionRequest("Retention expired"),
                authentication(actorId, "DATA_RETENTION_MANAGE")).message())
                .isEqualTo("Media deleted by policy");

        verify(tourMediaService).moderate(
                actorId,
                Set.of("MEDIA_MODERATE"),
                mediaId,
                new ModerateMediaRequest("APPROVE", null));
        verify(tourMediaService).hideByPolicy(
                actorId,
                Set.of("MEDIA_MODERATE"),
                mediaId,
                new PolicyMediaActionRequest("Privacy request"));
        verify(tourMediaService).deleteByPolicy(
                actorId,
                Set.of("DATA_RETENTION_MANAGE"),
                mediaId,
                new PolicyMediaActionRequest("Retention expired"));
    }

    @Test
    void getMediaReviewQueueAndRetryFaceProcessingDelegateToService() {
        UUID actorId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        UUID tourId = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(0, 20);
        MediaItemResponse item = sampleItem();
        Page<MediaItemResponse> queue = new PageImpl<>(List.of(item), pageable, 1);
        when(tourMediaService.getMedia(actorId, Set.of("MEDIA_VIEW"), mediaId)).thenReturn(item);
        when(tourMediaService.getReviewQueue(actorId, Set.of("MEDIA_MODERATE"), tourId, pageable)).thenReturn(queue);
        when(tourMediaService.retryFaceProcessing(actorId, Set.of("MEDIA_MODERATE"), mediaId)).thenReturn(item);

        assertThat(controller.getMedia(mediaId, authentication(actorId, "MEDIA_VIEW")).message())
                .isEqualTo("Media retrieved");
        assertThat(controller.getReviewQueue(tourId, pageable, authentication(actorId, "MEDIA_MODERATE")).message())
                .isEqualTo("Review queue retrieved");
        assertThat(controller.retryFaceProcessing(mediaId, authentication(actorId, "MEDIA_MODERATE")).message())
                .isEqualTo("Face processing retried");

        verify(tourMediaService).getMedia(actorId, Set.of("MEDIA_VIEW"), mediaId);
        verify(tourMediaService).getReviewQueue(actorId, Set.of("MEDIA_MODERATE"), tourId, pageable);
        verify(tourMediaService).retryFaceProcessing(actorId, Set.of("MEDIA_MODERATE"), mediaId);
    }

    @Test
    void deleteOwnOrAdminDelegatesToService() {
        UUID actorId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        MediaItemResponse item = sampleItem();
        when(tourMediaService.deleteOwnOrAdmin(actorId, Set.of("MEDIA_MANAGE"), mediaId)).thenReturn(item);

        assertThat(controller.deleteOwnOrAdmin(mediaId, authentication(actorId, "MEDIA_MANAGE")).message())
                .isEqualTo("Media deleted");
        verify(tourMediaService).deleteOwnOrAdmin(actorId, Set.of("MEDIA_MANAGE"), mediaId);
    }

    private Authentication authentication(UUID actorId, String... authorities) {
        return new UsernamePasswordAuthenticationToken(
                actorId.toString(),
                "N/A",
                java.util.Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList());
    }

    private MediaItemResponse sampleItem() {
        return new MediaItemResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                null,
                null,
                UUID.randomUUID(),
                "PARENT",
                UUID.randomUUID(),
                "https://cdn.example/media.jpg",
                MediaType.IMAGE,
                MediaStatus.APPROVED,
                "Caption",
                null,
                FaceProcessingStatus.COMPLETED,
                null,
                Instant.parse("2026-08-02T01:00:00Z"),
                Instant.parse("2026-08-02T01:01:00Z"),
                List.of(),
                new MediaInteractionResponse(0, 0, false, List.of()),
                null,
                false);
    }
}
