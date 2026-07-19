package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class TrackingScopeService {
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TrackingOperationAccessRepository operationAccessRepository;

    public TrackingScopeService(
            TrackerAssignmentRepository trackerAssignmentRepository,
            TrackingOperationAccessRepository operationAccessRepository) {
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.operationAccessRepository = operationAccessRepository;
    }

    public boolean canViewOperationPlanLocations(Authentication authentication, UUID operationPlanId) {
        return principal(authentication)
                .map(value -> operationAccessRepository.hasOperationAccess(value, operationPlanId))
                .orElse(false);
    }

    public Set<UUID> visibleVehicleAssignmentIds(Authentication authentication, UUID operationPlanId) {
        return principal(authentication)
                .map(value -> operationAccessRepository.visibleVehicleAssignments(value, operationPlanId))
                .orElseGet(Set::of);
    }

    public Set<UUID> visibleAssignmentIds(Authentication authentication, UUID operationPlanId) {
        return principal(authentication)
                .map(value -> operationAccessRepository.visibleAssignments(value, operationPlanId))
                .orElseGet(Set::of);
    }

    public boolean canViewVehicleLocation(Authentication authentication, UUID operationPlanId, UUID assignmentId) {
        if (operationPlanId == null || assignmentId == null) {
            return false;
        }
        Optional<TrackerAssignment> assignmentOpt = trackerAssignmentRepository.findById(assignmentId);
        if (assignmentOpt.isEmpty() || !assignmentOpt.get().isActive()) {
            return false;
        }
        TrackerAssignment assignment = assignmentOpt.get();
        if (!operationPlanId.equals(assignment.getOperationPlanId())
                || assignment.getTargetType() == AssignmentTargetType.SELECTED_STUDENT) {
            return false;
        }
        return visibleVehicleAssignmentIds(authentication, operationPlanId).contains(assignmentId);
    }

    public boolean canViewAssignmentTrail(
            Authentication authentication,
            UUID operationPlanId,
            UUID assignmentId,
            boolean reasonPresent) {
        if (operationPlanId == null || assignmentId == null) {
            return false;
        }
        Optional<TrackerAssignment> assignmentOpt = trackerAssignmentRepository.findById(assignmentId);
        if (assignmentOpt.isEmpty() || !assignmentOpt.get().isActive()) {
            return false;
        }
        TrackerAssignment assignment = assignmentOpt.get();
        if (!operationPlanId.equals(assignment.getOperationPlanId())) {
            return false;
        }
        if (assignment.getTargetType() == AssignmentTargetType.SELECTED_STUDENT) {
            return reasonPresent && canViewSelectedAssignment(authentication, assignment);
        }
        return canViewVehicleLocation(authentication, operationPlanId, assignmentId);
    }

    public boolean canViewSelectedStudentLatest(
            Authentication authentication,
            UUID operationPlanId,
            UUID studentId) {
        return findSelectedAssignment(operationPlanId, studentId)
                .filter(TrackerAssignment::isActive)
                .filter(assignment -> operationPlanId != null && operationPlanId.equals(assignment.getOperationPlanId()))
                .map(assignment -> canViewSelectedAssignment(authentication, assignment))
                .orElse(false);
    }

    public boolean canViewSelectedStudentTrail(
            Authentication authentication,
            UUID operationPlanId,
            UUID studentId,
            boolean reasonPresent) {
        return reasonPresent && canViewSelectedStudentLatest(authentication, operationPlanId, studentId);
    }

    public boolean canViewRawTelemetry(
            Authentication authentication,
            UUID operationPlanId,
            boolean reasonPresent) {
        if (!reasonPresent || operationPlanId == null) {
            return false;
        }
        return principal(authentication)
                .filter(value -> value.hasRole("TOUR_MANAGER"))
                .map(value -> operationAccessRepository.hasOperationAccess(value, operationPlanId))
                .orElse(false);
    }

    public Optional<TrackingPrincipal> principal(Authentication authentication) {
        return TrackingPrincipal.from(authentication);
    }

    private boolean canViewSelectedAssignment(Authentication authentication, TrackerAssignment assignment) {
        UUID operationPlanId = assignment.getOperationPlanId();
        UUID rosterStudentId = assignment.getRosterStudentId() != null
                ? assignment.getRosterStudentId()
                : assignment.getTargetId();
        if (operationPlanId == null || rosterStudentId == null
                || !assignment.isSchoolConfirmedAuthorization()
                || assignment.getSelectedTrackerReason() == null
                || assignment.getSelectedTrackerReason().isBlank()
                || !operationAccessRepository.hasIndividualTrackerConsent(operationPlanId, rosterStudentId)) {
            return false;
        }

        return principal(authentication).map(value -> {
            if (!operationAccessRepository.hasOperationAccess(value, operationPlanId)) {
                return false;
            }
            if (value.hasRole("PARENT")) {
                return operationAccessRepository.parentOwnsRosterStudent(
                        value.accountId(), operationPlanId, rosterStudentId);
            }
            return value.hasRole("TOUR_MANAGER")
                    || value.hasRole("TOUR_GUIDE")
                    || value.hasRole("SCHOOL_REPRESENTATIVE");
        }).orElse(false);
    }

    private Optional<TrackerAssignment> findSelectedAssignment(UUID operationPlanId, UUID studentId) {
        if (operationPlanId == null || studentId == null) {
            return Optional.empty();
        }
        return trackerAssignmentRepository
                .findByRosterStudentIdAndOperationPlanIdAndActiveTrue(studentId, operationPlanId)
                .or(() -> trackerAssignmentRepository.findByTargetTypeAndTargetIdAndOperationPlanIdAndActiveTrue(
                        AssignmentTargetType.SELECTED_STUDENT, studentId, operationPlanId));
    }
}
