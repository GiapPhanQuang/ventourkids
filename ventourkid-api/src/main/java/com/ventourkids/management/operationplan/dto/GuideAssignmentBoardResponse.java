package com.ventourkids.management.operationplan.dto;

import java.util.List;
import java.util.UUID;

/** Read model for the xe-centric guide assignment tab. */
public record GuideAssignmentBoardResponse(
        List<VehicleSlot> vehicles,
        List<GuideOnPlan> guidesOnPlan,
        Summary summary) {

    public record VehicleSlot(
            UUID id,
            String label,
            String vehicleType,
            String plateNumber,
            long studentCount,
            GuideRef guide,
            boolean coverageOk) {
    }

    public record GuideRef(
            UUID accompanyingId,
            UUID profileId,
            String fullName,
            String phone,
            String phoneMasked) {
    }

    public record GuideOnPlan(
            UUID accompanyingId,
            UUID profileId,
            String fullName,
            String phone,
            String phoneMasked,
            UUID vehicleId,
            String vehicleLabel,
            String availabilityStatus,
            boolean placeBlocked,
            String summary) {
    }

    public record Summary(
            long totalLoadedVehicles,
            long assignedCount,
            long missingCount,
            List<UUID> missingVehicleIds) {
    }
}
