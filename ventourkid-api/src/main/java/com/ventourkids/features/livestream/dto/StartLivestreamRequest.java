package com.ventourkids.features.livestream.dto;

import com.ventourkids.features.livestream.entity.LivestreamAudienceScope;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * Request body cho API khởi tạo livestream ({@code POST /api/v1/livestreams/start}).
 */
public record StartLivestreamRequest(
        @NotNull(message = "planItemId is required")
        UUID planItemId,

        UUID tourId,

        UUID operationVehicleId,

        UUID checkpointId,

        LivestreamAudienceScope audienceScope,

        List<UUID> audienceVehicleIds,

        String title,

        String description,

        String thumbnailUrl
) {
    public LivestreamAudienceScope resolvedAudienceScope() {
        return audienceScope != null ? audienceScope : LivestreamAudienceScope.VEHICLE;
    }
}
