package com.ventourkids.features.tracking.dto;

import java.util.List;

public record IncidentTraceDto(
        LastKnownLocationDto selectedStudentLocation,
        TrackerLocationDto vehicleLocation,
        List<TrailPointDto> trailPoints,
        String checkpointContext,
        String headcountContext) {
}
