package com.ventourkids.features.livestream.dto;

import java.util.List;
import java.time.Instant;
import java.util.UUID;

public record GuideLivestreamSetupOptionsResponse(
        UUID tourId,
        List<LivestreamSetupCheckpointOption> checkpoints,
        List<LivestreamSetupVehicleOption> vehicles,
        List<UUID> myVehicleIds,
        List<LivestreamSetupPlanItemOption> planItems
) {
    public record LivestreamSetupCheckpointOption(UUID id, String name, int sortOrder) {}

    public record LivestreamSetupVehicleOption(UUID id, String label) {}

    public record LivestreamSetupPlanItemOption(
            UUID id,
            UUID checkpointId,
            UUID operationVehicleId,
            String title,
            Instant plannedStart,
            Instant plannedEnd,
            String audienceScope,
            List<UUID> audienceVehicleIds,
            String checkpointName,
            String vehicleLabel) {}
}
