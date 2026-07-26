package com.ventourkids.features.livestream.dto;

import java.util.List;
import java.util.UUID;

public record GuideLivestreamSetupOptionsResponse(
        UUID tourId,
        List<LivestreamSetupCheckpointOption> checkpoints,
        List<LivestreamSetupVehicleOption> vehicles,
        List<UUID> myVehicleIds
) {
    public record LivestreamSetupCheckpointOption(UUID id, String name, int sortOrder) {}

    public record LivestreamSetupVehicleOption(UUID id, String label) {}
}
