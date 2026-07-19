package com.ventourkids.features.tracking.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TrackingSnapshotDto(
        UUID operationPlanId,
        Instant generatedAt,
        List<TrackerLocationDto> locations,
        List<TrackingEtaDto> etas,
        List<OperationCheckpointDto> checkpoints,
        List<TrackingAlertDto> activeAlerts) {
}
