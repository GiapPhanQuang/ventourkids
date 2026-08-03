package com.ventourkids.management.operationplan.dto;

import java.util.List;
import java.util.UUID;

/** Shared G11-guide coverage snapshot for READY gate + assignment board. */
public record GuideAssignmentCoverage(
        long totalLoadedVehicles,
        long assignedCount,
        long missingCount,
        List<UUID> missingVehicleIds,
        List<LoadedVehicle> loadedVehicles,
        List<String> problems) {

    public record LoadedVehicle(
            UUID vehicleId,
            String vehicleType,
            String externalLabel,
            String plateNumber,
            long studentCount,
            UUID tourGuideProfileId,
            boolean coverageOk,
            String problem) {
    }

    public boolean passed() {
        return problems == null || problems.isEmpty();
    }
}
