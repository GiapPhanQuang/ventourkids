package com.ventourkids.features.livestream.event;

import com.ventourkids.features.livestream.entity.LivestreamAudienceScope;

import java.util.List;
import java.util.UUID;

public record LivestreamStartedEvent(
        UUID sessionId,
        UUID tourId,
        UUID operationVehicleId,
        UUID checkpointId,
        LivestreamAudienceScope audienceScope,
        List<UUID> audienceVehicleIds,
        List<UUID> recipientParentAccountIds,
        String title,
        String checkpointName
) {}
