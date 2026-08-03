package com.ventourkids.features.media.dto;

import jakarta.validation.constraints.Size;

import java.util.UUID;

public record UpdateMediaRequest(
        @Size(max = 500)
        String caption,
        UUID activityId,
        UUID checkpointId,
        UUID groupId
) {
}
