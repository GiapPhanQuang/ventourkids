package com.ventourkids.features.livestream.dto;

import com.ventourkids.features.livestream.entity.LivestreamAudienceScope;
import com.ventourkids.features.livestream.entity.LivestreamStatus;

import java.time.Instant;
import java.util.UUID;

public record LivestreamSessionResponse(
        UUID id,
        UUID tourId,
        UUID operationPlanItemId,
        UUID guideId,
        UUID operationVehicleId,
        UUID checkpointId,
        LivestreamAudienceScope audienceScope,
        String title,
        String description,
        String tourName,
        String schoolName,
        String guideName,
        String vehicleLabel,
        String checkpointName,
        LivestreamStatus status,
        int viewerCount,
        String s3Url,
        String thumbnailUrl,
        Instant startedAt,
        Instant endedAt
) {}
