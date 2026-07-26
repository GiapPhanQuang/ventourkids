package com.ventourkids.features.livestream.dto;

import com.ventourkids.features.livestream.entity.LivestreamAudienceScope;

import java.time.Instant;
import java.util.UUID;

public record ParentActiveLivestreamResponse(
        UUID sessionId,
        UUID tourId,
        String tourName,
        UUID operationVehicleId,
        String vehicleLabel,
        UUID checkpointId,
        String checkpointName,
        LivestreamAudienceScope audienceScope,
        String title,
        Instant startedAt
) {}
