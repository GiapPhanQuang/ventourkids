package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.TrackerLocationDto;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.LatestTrackerLocationRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class LocationSnapshotService {
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TelemetryEventRepository telemetryEventRepository;
    private final LatestTrackerLocationRepository latestLocationRepository;
    private final TrackingVisibilityService trackingVisibilityService;

    public LocationSnapshotService(
            TrackerAssignmentRepository trackerAssignmentRepository,
            TelemetryEventRepository telemetryEventRepository,
            LatestTrackerLocationRepository latestLocationRepository,
            TrackingVisibilityService trackingVisibilityService) {
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.telemetryEventRepository = telemetryEventRepository;
        this.latestLocationRepository = latestLocationRepository;
        this.trackingVisibilityService = trackingVisibilityService;
    }

    public List<TrackerLocationDto> locationsForOperationPlan(
            UUID operationPlanId,
            String role,
            Collection<UUID> visibleAssignmentIds) {
        Set<UUID> visible = visibleAssignmentIds == null ? Set.of() : Set.copyOf(visibleAssignmentIds);
        return trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId).stream()
                .filter(assignment -> visible.contains(assignment.getId()))
                .map(assignment -> locationForAssignment(assignment, role))
                .flatMap(Optional::stream)
                .toList();
    }

    /**
     * Compatibility path for internal snapshot builders. HTTP controllers must pass
     * the assignment IDs resolved by {@link TrackingScopeService}.
     */
    public List<TrackerLocationDto> locationsForOperationPlan(UUID operationPlanId, String role) {
        List<TrackerAssignment> assignments = trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId);
        Set<UUID> visible = assignments.stream()
                .filter(assignment -> assignment.getTargetType() != AssignmentTargetType.SELECTED_STUDENT)
                .map(TrackerAssignment::getId)
                .collect(java.util.stream.Collectors.toSet());
        return locationsForOperationPlan(operationPlanId, role, visible);
    }

    public Optional<TrackerLocationDto> locationForAssignment(UUID assignmentId, String role) {
        return trackerAssignmentRepository.findById(assignmentId)
                .filter(TrackerAssignment::isActive)
                .flatMap(assignment -> locationForAssignment(assignment, role));
    }

    private Optional<TrackerLocationDto> locationForAssignment(TrackerAssignment assignment, String role) {
        return latestLocationRepository.findById(assignment.getId())
                .map(latest -> trackingVisibilityService.sanitize(latest, assignment, role, false))
                .or(() -> latestEventForAssignment(assignment.getId())
                        .map(event -> trackingVisibilityService.sanitize(event, assignment, role, false)));
    }

    private Optional<TelemetryEvent> latestEventForAssignment(UUID assignmentId) {
        return telemetryEventRepository.findFirstByAssignmentIdOrderByRecordedAtDesc(assignmentId);
    }
}
