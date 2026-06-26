package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class TrackerAssignmentService {
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final QrDeviceValidationService qrDeviceValidationService;
    private final TrackingAuditService trackingAuditService;

    public TrackerAssignmentService(
            TrackerAssignmentRepository trackerAssignmentRepository,
            QrDeviceValidationService qrDeviceValidationService,
            TrackingAuditService trackingAuditService) {
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.qrDeviceValidationService = qrDeviceValidationService;
        this.trackingAuditService = trackingAuditService;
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
        if (reason == null || reason.isBlank()) {
            throw new AppException(
                    TrackingErrorCodes.SELECTED_TRACKER_REASON_REQUIRED,
                    "Selected tracker reason is required",
                    HttpStatus.BAD_REQUEST);
        }
        if (!schoolConfirmedAuthorization) {
            throw new AppException(
                    TrackingErrorCodes.SELECTED_TRACKER_AUTHORIZATION_REQUIRED,
                    "School-confirmed authorization is required",
                    HttpStatus.BAD_REQUEST);
        }
        return assign(deviceCode, AssignmentTargetType.SELECTED_STUDENT, studentId, operationPlanId, reason, true);
    }

    @Transactional
    public TrackerAssignment assign(
            String deviceCode,
            AssignmentTargetType targetType,
            UUID targetId,
            UUID operationPlanId,
            String reason,
            boolean schoolConfirmedAuthorization) {
        if (targetType == AssignmentTargetType.GROUP) {
            throw new AppException(
                    TrackingErrorCodes.TELEMETRY_VALIDATION_FAILED,
                    "GROUP tracking target is not supported in MVP",
                    HttpStatus.BAD_REQUEST);
        }
        GpsDevice device = qrDeviceValidationService.validateActiveDeviceCode(deviceCode);
        if (trackerAssignmentRepository.existsByDeviceAndActiveTrue(device)) {
            throw new AppException(
                    TrackingErrorCodes.DEVICE_ALREADY_ASSIGNED,
                    "Device is already assigned",
                    HttpStatus.CONFLICT);
        }
        trackerAssignmentRepository.findByTargetTypeAndTargetIdAndActiveTrue(targetType, targetId)
                .ifPresent(existing -> {
                    throw new AppException(
                            TrackingErrorCodes.DEVICE_ALREADY_ASSIGNED,
                            "Target already has an active tracker",
                            HttpStatus.CONFLICT);
                });

        TrackerAssignment assignment = new TrackerAssignment();
        assignment.setDevice(device);
        assignment.setTargetType(targetType);
        assignment.setTargetId(targetId);
        assignment.setOperationPlanId(operationPlanId);
        assignment.setSelectedTrackerReason(reason);
        assignment.setSchoolConfirmedAuthorization(schoolConfirmedAuthorization);
        TrackerAssignment saved = trackerAssignmentRepository.save(assignment);
        trackingAuditService.record(
                null,
                null,
                targetType == AssignmentTargetType.SELECTED_STUDENT
                        ? "SELECTED_TRACKER_PLAN_CREATED"
                        : "TRACKER_ASSIGNED",
                saved.getId(),
                reason,
                "ALLOWED");
        return saved;
    }
}
