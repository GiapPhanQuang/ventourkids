package com.ventourkids.features.livestream.dto;

import com.ventourkids.features.livestream.entity.LivestreamAudienceScope;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Request body cho API khởi tạo livestream ({@code POST /api/v1/livestreams/start}).
 */
public record StartLivestreamRequest(
        @NotNull(message = "tourId is required")
        UUID tourId,

        @NotNull(message = "operationVehicleId is required")
        UUID operationVehicleId,

        @NotNull(message = "checkpointId is required")
        UUID checkpointId,

        LivestreamAudienceScope audienceScope,

        List<UUID> audienceVehicleIds,

        @NotBlank(message = "title is required")
        @Size(max = 255)
        String title,

        String description,

        String thumbnailUrl
) {
    public LivestreamAudienceScope resolvedAudienceScope() {
        return audienceScope != null ? audienceScope : LivestreamAudienceScope.VEHICLE;
    }
}
