package com.ventourkids.features.media.dto;

import com.ventourkids.features.media.entity.FaceProcessingStatus;
import com.ventourkids.features.media.entity.MediaStatus;
import com.ventourkids.features.media.entity.MediaType;

import java.util.List;
import java.util.UUID;

public record MediaUploadResponse(
        UUID mediaId,
        UUID documentMetadataId,
        MediaType mediaType,
        MediaStatus status,
        FaceProcessingStatus faceProcessingStatus,
        int detectedFaceCount,
        List<FaceMatchResponse> faceMatches
) {
}
