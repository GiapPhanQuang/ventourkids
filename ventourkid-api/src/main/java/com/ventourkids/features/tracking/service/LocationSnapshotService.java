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
                .filter(assignment -> canIncludeAssignment(assignment, role))
                .map(assignment -> latestEventForAssignment(assignment.getId())
                        .map(event -> trackingVisibilityService.sanitize(event, assignment, role, false)))
                .flatMap(Optional::stream)
                .toList();
    }

    public Optional<TrackerLocationDto> locationForAssignment(UUID assignmentId, String role) {
        return trackerAssignmentRepository.findById(assignmentId)
                .flatMap(assignment -> latestEventForAssignment(assignmentId)
                        .map(event -> trackingVisibilityService.sanitize(event, assignment, role, false)));
    }

    private Optional<TelemetryEvent> latestEventForAssignment(UUID assignmentId) {
        return telemetryEventRepository.findFirstByAssignmentIdOrderByRecordedAtDesc(assignmentId);
    }

    private boolean canIncludeAssignment(TrackerAssignment assignment, String role) {
        String cleanRole = role != null && role.startsWith("ROLE_") ? role.substring(5) : role;
        if (assignment.getTargetType() == com.ventourkids.features.tracking.entity.AssignmentTargetType.SELECTED_STUDENT) {
            if ("PARENT".equalsIgnoreCase(cleanRole) || "SALES_STAFF".equalsIgnoreCase(cleanRole)) {
                return false;
            }
            return assignment.isSchoolConfirmedAuthorization()
                    && assignment.getSelectedTrackerReason() != null
                    && !assignment.getSelectedTrackerReason().isBlank();
        }
        return true;
    }
}
