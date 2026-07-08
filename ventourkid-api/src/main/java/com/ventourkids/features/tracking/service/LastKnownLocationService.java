package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.LastKnownLocationDto;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class LastKnownLocationService {
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TelemetryEventRepository telemetryEventRepository;

    public LastKnownLocationService(TrackerAssignmentRepository trackerAssignmentRepository,
                                    TelemetryEventRepository telemetryEventRepository) {
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.telemetryEventRepository = telemetryEventRepository;
    }

    public Optional<LastKnownLocationDto> getLastKnownLocation(UUID studentId) {
        return getLastKnownLocation(studentId, null);
    }

    public Optional<LastKnownLocationDto> getLastKnownLocation(UUID studentId, UUID operationPlanId) {
        Optional<TrackerAssignment> assignmentOpt;
        if (operationPlanId != null) {
            assignmentOpt = trackerAssignmentRepository.findByTargetTypeAndTargetIdAndOperationPlanIdAndActiveTrue(
                    AssignmentTargetType.SELECTED_STUDENT, studentId, operationPlanId);
        } else {
            assignmentOpt = trackerAssignmentRepository.findByTargetTypeAndTargetIdAndActiveTrue(
                    AssignmentTargetType.SELECTED_STUDENT, studentId);
        }
        if (assignmentOpt.isEmpty()) {
            return Optional.empty();
        }

        TrackerAssignment assignment = assignmentOpt.get();
        if (!assignment.isSchoolConfirmedAuthorization()) {
            throw new AppException(
                    TrackingErrorCodes.SELECTED_TRACKER_AUTHORIZATION_REQUIRED,
                    "Selected student tracker requires school confirmation",
                    HttpStatus.FORBIDDEN);
        }
        if (assignment.getSelectedTrackerReason() == null || assignment.getSelectedTrackerReason().isBlank()) {
            throw new AppException(
                    TrackingErrorCodes.SELECTED_TRACKER_REASON_REQUIRED,
                    "Selected student tracker requires reason",
                    HttpStatus.FORBIDDEN);
        }

        Optional<TelemetryEvent> eventOpt = telemetryEventRepository.findFirstByAssignmentIdOrderByRecordedAtDesc(assignment.getId());
        if (eventOpt.isEmpty()) {
            return Optional.empty();
        }

        TelemetryEvent event = eventOpt.get();
        long age = Math.max(0, Instant.now().getEpochSecond() - event.getRecordedAt().getEpochSecond());
        TrackerState state = event.getDevice() != null && event.getDevice().getTrackerState() != null
                ? event.getDevice().getTrackerState()
                : TrackerState.ACTIVE;

        return Optional.of(new LastKnownLocationDto(
                assignment.getId(),
                assignment.getTargetType(),
                assignment.getTargetId(),
                event.getLatitude(),
                event.getLongitude(),
                event.getRecordedAt(),
                state,
                age,
                event.getBatteryLevel(),
                event.getSourceType() != null ? event.getSourceType().name() : "GPS"
        ));
    }
}
