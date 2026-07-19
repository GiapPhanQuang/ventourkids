package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.DeviceProvisioningStatus;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.OperationVehicleRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class TrackerAssignmentService {
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final QrDeviceValidationService qrDeviceValidationService;

    private final OperationVehicleRepository vehicleRepository;
    private final BookingRosterStudentRepository studentRepository;
    private final TrackingOperationAccessRepository accessRepository;
    private final GpsDeviceRepository deviceRepository;
    private final TrackingAuditPersistenceService auditService;

    @Autowired
    public TrackerAssignmentService(
            TrackerAssignmentRepository trackerAssignmentRepository,
            QrDeviceValidationService qrDeviceValidationService,
            OperationVehicleRepository vehicleRepository,
            BookingRosterStudentRepository studentRepository,
            TrackingOperationAccessRepository accessRepository,
            GpsDeviceRepository deviceRepository,
            TrackingAuditPersistenceService auditService) {
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.qrDeviceValidationService = qrDeviceValidationService;

        this.vehicleRepository = vehicleRepository;
        this.studentRepository = studentRepository;
        this.accessRepository = accessRepository;
        this.deviceRepository = deviceRepository;
        this.auditService = auditService;
    }

    /** Compatibility constructor used by focused legacy unit tests. */
    public TrackerAssignmentService(
            TrackerAssignmentRepository trackerAssignmentRepository,
            QrDeviceValidationService qrDeviceValidationService,
            TrackingAuditPersistenceService auditService) {
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.qrDeviceValidationService = qrDeviceValidationService;
        this.vehicleRepository = null;
        this.studentRepository = null;
        this.accessRepository = null;
        this.deviceRepository = null;
        this.auditService = auditService;
    }

    @Transactional
    public TrackerAssignment assignVehicleTracker(String deviceCode, UUID vehicleId, UUID operationPlanId) {
        return assign(deviceCode, AssignmentTargetType.VEHICLE, vehicleId, operationPlanId, null, false);
    }

    @Transactional
    public TrackerAssignment prepareSelectedStudentTracker(
            String deviceCode,
            UUID studentId,
            UUID operationPlanId,
            String reason,
            boolean schoolConfirmedAuthorization) {
        validateSelectedTracker(reason, schoolConfirmedAuthorization);
        return assign(deviceCode, AssignmentTargetType.SELECTED_STUDENT, studentId,
                operationPlanId, reason, schoolConfirmedAuthorization);
    }

    @Transactional
    public TrackerAssignment assign(
            String deviceCode,
            AssignmentTargetType targetType,
            UUID targetId,
            UUID operationPlanId,
            String reason,
            boolean schoolConfirmedAuthorization) {
        return create(deviceCode, targetType, targetId, operationPlanId, reason,
                schoolConfirmedAuthorization, null, false);
    }

    @Transactional
    public TrackerAssignment assignByOperator(
            String deviceCode,
            AssignmentTargetType targetType,
            UUID targetId,
            UUID operationPlanId,
            String reason,
            boolean schoolConfirmedAuthorization,
            TrackingPrincipal operator) {
        if (operator == null || !operator.hasRole("TOUR_OPERATOR_STAFF")
                || !accessRepository.hasActiveStaffDuty(
                        operator.accountId(), operationPlanId, "TOUR_OPERATOR_STAFF")) {
            throw denied("Tour operator is not assigned to this operation");
        }
        return create(deviceCode, targetType, targetId, operationPlanId, reason,
                schoolConfirmedAuthorization, operator, true);
    }

    @Transactional
    public TrackerAssignment assignReplacement(
            String deviceCode,
            TrackerAssignment previous,
            TrackingPrincipal guide) {
        return create(deviceCode, previous.getTargetType(), previous.getTargetId(),
                previous.getOperationPlanId(), previous.getSelectedTrackerReason(),
                previous.isSchoolConfirmedAuthorization(), guide, true);
    }

    private TrackerAssignment create(
            String deviceCode,
            AssignmentTargetType targetType,
            UUID targetId,
            UUID operationPlanId,
            String reason,
            boolean schoolConfirmedAuthorization,
            TrackingPrincipal actor,
            boolean validateConcreteTarget) {
        if (targetType == AssignmentTargetType.GROUP) {
            throw new AppException(TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "GROUP tracking target is not supported", HttpStatus.BAD_REQUEST);
        }
        if (targetType == AssignmentTargetType.SELECTED_STUDENT) {
            validateSelectedTracker(reason, schoolConfirmedAuthorization);
        }

        GpsDevice device = qrDeviceValidationService.validateActiveDeviceCode(deviceCode);
        if (device.getProvisioningStatus() != DeviceProvisioningStatus.READY) {
            throw new AppException(TrackingErrorCodes.QR_DEVICE_CODE_INVALID,
                    "GPS device is not ready for assignment", HttpStatus.CONFLICT);
        }
        if (trackerAssignmentRepository.existsByDeviceAndActiveTrue(device)) {
            throw alreadyAssigned("Device is already assigned");
        }

        UUID operationVehicleId = null;
        UUID rosterStudentId = null;
        if (validateConcreteTarget && vehicleRepository != null) {
            if (targetType == AssignmentTargetType.VEHICLE) {
                operationVehicleId = vehicleRepository.findByIdAndOperationPlanId(targetId, operationPlanId)
                        .filter(value -> "ACTIVE".equals(value.getStatus()))
                        .map(value -> value.getId())
                        .orElseThrow(() -> new AppException("TRK_OPERATION_VEHICLE_NOT_FOUND",
                                "Operation vehicle was not found", HttpStatus.NOT_FOUND));
                if (trackerAssignmentRepository.findByOperationVehicleIdAndActiveTrue(operationVehicleId).isPresent()) {
                    throw alreadyAssigned("Vehicle already has an active tracker");
                }
            } else {
                rosterStudentId = studentRepository.findById(targetId)
                        .filter(value -> operationPlanId.equals(value.getOperationPlanId()))
                        .filter(value -> value.getRosterStatus() == RosterStatus.ACTIVE)
                        .map(value -> value.getId())
                        .orElseThrow(() -> new AppException("TRK_ROSTER_STUDENT_NOT_FOUND",
                                "Active roster student was not found in this operation", HttpStatus.NOT_FOUND));
                if (!accessRepository.hasIndividualTrackerConsent(operationPlanId, rosterStudentId)) {
                    throw new AppException(TrackingErrorCodes.SELECTED_TRACKER_AUTHORIZATION_REQUIRED,
                            "Individual tracker consent is not granted", HttpStatus.CONFLICT);
                }
                if (trackerAssignmentRepository
                        .findByRosterStudentIdAndOperationPlanIdAndActiveTrue(rosterStudentId, operationPlanId)
                        .isPresent()) {
                    throw alreadyAssigned("Roster student already has an active tracker");
                }
            }
        } else {
            trackerAssignmentRepository.findByTargetTypeAndTargetIdAndActiveTrue(targetType, targetId)
                    .ifPresent(existing -> {
                        throw alreadyAssigned("Target already has an active tracker");
                    });
        }

        TrackerAssignment assignment = new TrackerAssignment();
        assignment.setDevice(device);
        assignment.setTargetType(targetType);
        assignment.setTargetId(targetId);
        assignment.setOperationPlanId(operationPlanId);
        assignment.setOperationVehicleId(operationVehicleId);
        assignment.setRosterStudentId(rosterStudentId);
        assignment.setAssignedByAccountId(actor == null ? null : actor.accountId());
        assignment.setSelectedTrackerReason(reason);
        assignment.setSchoolConfirmedAuthorization(schoolConfirmedAuthorization);
        device.setTrackerState(TrackerState.ACTIVE);
        if (deviceRepository != null) {
            deviceRepository.save(device);
        }
        try {
            TrackerAssignment saved = trackerAssignmentRepository.save(assignment);
            trackerAssignmentRepository.flush();
            auditAssignment(saved, actor, reason);
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw alreadyAssigned("Device or target was assigned concurrently");
        }
    }

    private void validateSelectedTracker(String reason, boolean schoolConfirmedAuthorization) {
        if (reason == null || reason.isBlank()) {
            throw new AppException(TrackingErrorCodes.SELECTED_TRACKER_REASON_REQUIRED,
                    "Selected tracker reason is required", HttpStatus.BAD_REQUEST);
        }
        if (!schoolConfirmedAuthorization) {
            throw new AppException(TrackingErrorCodes.SELECTED_TRACKER_AUTHORIZATION_REQUIRED,
                    "School-confirmed authorization is required", HttpStatus.BAD_REQUEST);
        }
    }

    private void auditAssignment(TrackerAssignment assignment, TrackingPrincipal actor, String reason) {
        auditService.record(actor == null ? null : actor.accountId(), actor == null ? null : actor.role(),
                assignment.getOperationPlanId(), assignment.getTargetType(), assignment.getTargetId(),
                assignment.getId(), com.ventourkids.features.tracking.entity.TrackingAuditAction.TRACKER_ASSIGNED,
                reason, "ALLOWED", null);
    }

    private AppException alreadyAssigned(String message) {
        return new AppException(TrackingErrorCodes.DEVICE_ALREADY_ASSIGNED, message, HttpStatus.CONFLICT);
    }

    private AppException denied(String message) {
        return new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, message, HttpStatus.FORBIDDEN);
    }
}
