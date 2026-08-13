package com.ventourkids.features.tracking.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class TrackerBackupCustodyDto {
    private TrackerBackupCustodyDto() { }

    public record HandoverRequest(UUID operationPlanId, UUID tourGuideProfileId, List<UUID> deviceIds) { }

    public record BackupAssignmentResponse(UUID assignmentId, UUID deviceId, String deviceCode,
                                           UUID operationPlanId, UUID tourGuideProfileId,
                                           boolean active, Instant handedOverAt) { }

    public record AvailableBackupDeviceResponse(UUID deviceId, String deviceCode,
                                                Integer batteryLevel, String signalStatus) { }
}
