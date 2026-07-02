package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.TrackerLocationDto;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class LocationSnapshotService {
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TelemetryEventRepository telemetryEventRepository;
    private final TrackingVisibilityService trackingVisibilityService;

    public LocationSnapshotService(
            TrackerAssignmentRepository trackerAssignmentRepository,
            TelemetryEventRepository telemetryEventRepository,
            TrackingVisibilityService trackingVisibilityService) {
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.telemetryEventRepository = telemetryEventRepository;
        this.trackingVisibilityService = trackingVisibilityService;
    }

    public List<TrackerLocationDto> locationsForOperationPlan(UUID operationPlanId, String role) {
        return trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId).stream()
                .map(TrackerAssignment::getId)
                .map(this::latestEventForAssignment)
                .flatMap(Optional::stream)
                .map(event -> trackingVisibilityService.sanitize(event, role, false))
                .toList();
    }

    public Optional<TrackerLocationDto> locationForAssignment(UUID assignmentId, String role) {
        return latestEventForAssignment(assignmentId)
                .map(event -> trackingVisibilityService.sanitize(event, role, false));
    }

    private Optional<TelemetryEvent> latestEventForAssignment(UUID assignmentId) {
        return telemetryEventRepository.findFirstByAssignmentIdOrderByRecordedAtDesc(assignmentId);
    }
}
