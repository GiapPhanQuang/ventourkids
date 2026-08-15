package com.ventourkids.features.media.dto;

import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MediaItemResponse(
        UUID id,
        UUID tourId,
        UUID activityId,
        UUID checkpointId,
        UUID groupId,
        UUID uploaderAccountId,
        String uploaderRole,
        UUID documentMetadataId,
        String fileUrl,
        MediaType mediaType,
        MediaStatus status,
        String caption,
        String rejectionReason,
        FaceProcessingStatus faceProcessingStatus,
        String faceProcessingError,
        Instant capturedAt,
        Instant createdAt,
        List<FaceMatchResponse> faceMatches,
        MediaInteractionResponse interactions,
        UUID livestreamSessionId,
        String thumbnailUrl
) {
}
