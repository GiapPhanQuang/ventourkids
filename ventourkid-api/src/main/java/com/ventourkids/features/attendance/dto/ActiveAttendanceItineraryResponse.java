package com.ventourkids.features.attendance.dto;

import java.util.List;
import java.util.UUID;

public record ActiveAttendanceItineraryResponse(
        UUID tourId,
        List<UUID> myVehicleIds,
        List<ActiveAttendanceItineraryVehicleResponse> vehicles,
        List<ActiveAttendanceItineraryCheckpointResponse> checkpoints,
        List<ActiveAttendanceItineraryItemResponse> items,
        UUID operationVehicleId,
        UUID currentCheckpointId,
        String currentCheckpointName,
        UUID nextCheckpointId,
        String nextCheckpointName) {
}
