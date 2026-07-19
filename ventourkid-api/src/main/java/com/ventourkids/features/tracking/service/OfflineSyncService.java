package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.TrackerAssignment;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class OfflineSyncService {
    private final TrackerReplacementService trackerReplacementService;
    private final Map<String, UUID> processedSyncOperations = new ConcurrentHashMap<>();

    public OfflineSyncService(TrackerReplacementService trackerReplacementService) {
        this.trackerReplacementService = trackerReplacementService;
    }

    public UUID syncReplacementOnce(
            String offlineOperationId,
            UUID oldAssignmentId,
            String newDeviceCode,
            UUID actorAccountId,
            String reason) {
        return processedSyncOperations.computeIfAbsent(offlineOperationId, ignored -> {
            TrackerAssignment assignment = trackerReplacementService.replace(
                    oldAssignmentId,
                    newDeviceCode,
                    new TrackingPrincipal(actorAccountId, "TOUR_GUIDE"),
                    reason);
            return assignment.getId();
        });
    }
}
