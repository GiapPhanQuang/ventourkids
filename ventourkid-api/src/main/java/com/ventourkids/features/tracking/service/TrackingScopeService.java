package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class TrackingScopeService {
    private final TrackerAssignmentRepository trackerAssignmentRepository;

    public TrackingScopeService(TrackerAssignmentRepository trackerAssignmentRepository) {
        this.trackerAssignmentRepository = trackerAssignmentRepository;
    }

    public boolean canViewOperationPlanLocations(Authentication authentication, UUID operationPlanId) {
        if (authentication == null) {
            return false;
        }
        String role = extractRole(authentication);
        if ("PARENT".equalsIgnoreCase(role) && operationPlanId == null) {
            return false;
        }
        // TODO(PROD): replace role-only fallback with booking/operation-plan membership check.
        return isOperationLocationRole(role);
    }

    public boolean canViewVehicleLocation(Authentication authentication, UUID operationPlanId, UUID assignmentId) {
        if (authentication == null) {
            return false;
        }
        Optional<TrackerAssignment> assignmentOpt = trackerAssignmentRepository.findById(assignmentId);
        if (assignmentOpt.isEmpty() || !assignmentOpt.get().isActive()) {
            return false;
        }
        TrackerAssignment assignment = assignmentOpt.get();
        if (operationPlanId != null && !operationPlanId.equals(assignment.getOperationPlanId())) {
            return false;
        }
        if (assignment.getTargetType() == AssignmentTargetType.SELECTED_STUDENT) {
            return canViewSelectedAssignmentLatest(authentication, operationPlanId, assignment);
        }
        String role = extractRole(authentication);
        // TODO(PROD): replace role-only fallback with booking/operation-plan membership check.
        return isOperationLocationRole(role);
    }

    public boolean canViewAssignmentTrail(Authentication authentication, UUID operationPlanId, UUID assignmentId, boolean reasonPresent) {
        Optional<TrackerAssignment> assignmentOpt = trackerAssignmentRepository.findById(assignmentId);
        if (assignmentOpt.isEmpty() || !assignmentOpt.get().isActive()) {
            return false;
        }
        TrackerAssignment assignment = assignmentOpt.get();
        if (operationPlanId != null && !operationPlanId.equals(assignment.getOperationPlanId())) {
            return false;
        }
        if (assignment.getTargetType() == AssignmentTargetType.SELECTED_STUDENT) {
            return canViewSelectedAssignmentTrail(authentication, operationPlanId, assignment, reasonPresent);
        }
        return canViewVehicleLocation(authentication, operationPlanId, assignmentId);
    }

    private boolean isInternalStaffRole(String role) {
        if (role == null) return false;
        return "ADMIN".equalsIgnoreCase(role) ||
               "TOUR_MANAGER".equalsIgnoreCase(role) ||
               "TOUR_GUIDE".equalsIgnoreCase(role) ||
               "TOUR_OPERATOR_STAFF".equalsIgnoreCase(role) ||
               "TEACHER".equalsIgnoreCase(role) ||
               "DRIVER".equalsIgnoreCase(role) ||
               "SUPPORT".equalsIgnoreCase(role) ||
               "ESCORT".equalsIgnoreCase(role);
    }

    private boolean isOperationLocationRole(String role) {
        return isInternalStaffRole(role) || "PARENT".equalsIgnoreCase(role);
    }

    public boolean canViewSelectedStudentLatest(Authentication authentication, UUID operationPlanId, UUID studentId) {
        if (authentication == null) {
            return false;
        }
        String role = extractRole(authentication);
        if (role == null || "SALES_STAFF".equalsIgnoreCase(role) || "PARENT".equalsIgnoreCase(role)) {
            return false;
        }
        // Check assignment authorization
        Optional<TrackerAssignment> assignmentOpt;
        if (operationPlanId != null) {
            assignmentOpt = trackerAssignmentRepository.findByTargetTypeAndTargetIdAndOperationPlanIdAndActiveTrue(
                    AssignmentTargetType.SELECTED_STUDENT, studentId, operationPlanId);
        } else {
            assignmentOpt = trackerAssignmentRepository.findByTargetTypeAndTargetIdAndActiveTrue(
                    AssignmentTargetType.SELECTED_STUDENT, studentId);
        }
        if (assignmentOpt.isEmpty()) {
            return false;
        }
        return canViewSelectedAssignmentLatest(authentication, operationPlanId, assignmentOpt.get());
    }

    public boolean canViewSelectedStudentTrail(Authentication authentication, UUID operationPlanId, UUID studentId, boolean reasonPresent) {
        if (!canViewSelectedStudentLatest(authentication, operationPlanId, studentId)) {
            return false;
        }
        return reasonPresent;
    }

    public boolean canViewRawTelemetry(Authentication authentication, UUID operationPlanId, boolean reasonPresent) {
        if (authentication == null) {
            return false;
        }
        String role = extractRole(authentication);
        if (!"ADMIN".equalsIgnoreCase(role) && !"TOUR_MANAGER".equalsIgnoreCase(role)) {
            return false;
        }
        return reasonPresent;
    }

    private String extractRole(Authentication auth) {
        if (auth == null || auth.getAuthorities() == null) {
            return null;
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(r -> r.startsWith("ROLE_") ? r.substring(5) : r)
                .findFirst()
                .orElse(null);
    }

    private boolean canViewSelectedAssignmentLatest(Authentication authentication, UUID operationPlanId, TrackerAssignment assignment) {
        String role = extractRole(authentication);
        if (!isInternalStaffRole(role) || "SALES_STAFF".equalsIgnoreCase(role) || "PARENT".equalsIgnoreCase(role)) {
            return false;
        }
        if (operationPlanId != null && !operationPlanId.equals(assignment.getOperationPlanId())) {
            return false;
        }
        return assignment.isSchoolConfirmedAuthorization()
                && assignment.getSelectedTrackerReason() != null
                && !assignment.getSelectedTrackerReason().isBlank();
    }

    private boolean canViewSelectedAssignmentTrail(Authentication authentication, UUID operationPlanId, TrackerAssignment assignment, boolean reasonPresent) {
        return reasonPresent && canViewSelectedAssignmentLatest(authentication, operationPlanId, assignment);
    }
}
