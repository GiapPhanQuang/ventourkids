package com.ventourkids.features.attendance.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ActiveAttendanceSessionResponse(
        UUID sessionId,
        UUID checkpointId,
        UUID planItemId,
        UUID operationVehicleId,
        String sessionName,
        String sessionType,
        String status,
        Instant startedAt,
        Instant closedAt,
        Map<String, Integer> summary
) {
}
