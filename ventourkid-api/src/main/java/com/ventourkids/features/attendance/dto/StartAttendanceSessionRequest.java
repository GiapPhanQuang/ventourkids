package com.ventourkids.features.attendance.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record StartAttendanceSessionRequest(
        @NotNull UUID planItemId,
        UUID tourId,
        UUID checkpointId,
        String sessionName,
        String sessionType,
        List<UUID> groupIds,
        /** When set, session is scoped to this vehicle and operators join the same OPEN session. */
        UUID operationVehicleId
) {
}
