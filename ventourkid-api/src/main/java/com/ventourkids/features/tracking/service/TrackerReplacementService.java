package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.entity.DeviceCredentialStatus;
import com.ventourkids.features.tracking.entity.BrokerSyncStatus;
import com.ventourkids.features.tracking.entity.DeviceProvisioningStatus;
import com.ventourkids.features.tracking.entity.DeviceReplacementLog;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.entity.TrackingAlertSeverity;
import com.ventourkids.features.tracking.entity.TrackingAlertType;
import com.ventourkids.features.tracking.entity.TrackingAuditAction;
import com.ventourkids.features.tracking.dto.TrackerReplacementPreviewDto;
import com.ventourkids.features.tracking.repository.DeviceReplacementLogRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceCredentialRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TrackerReplacementService {
    private final TrackerAssignmentRepository assignmentRepository;
    private final TrackerAssignmentService assignmentService;
    private final DeviceReplacementLogRepository replacementLogRepository;
    private final GpsDeviceRepository deviceRepository;
    private final GpsDeviceCredentialRepository credentialRepository;
    private final TrackingOperationAccessRepository accessRepository;
    private final TrackingAuditPersistenceService auditService;
    private final TrackingAlertService alertService;
    private final MosquittoDynamicSecurityClient brokerClient;

    public TrackerReplacementService(
            TrackerAssignmentRepository assignmentRepository,
            TrackerAssignmentService assignmentService,
            DeviceReplacementLogRepository replacementLogRepository,
            GpsDeviceRepository deviceRepository,
            GpsDeviceCredentialRepository credentialRepository,
            TrackingOperationAccessRepository accessRepository,
            TrackingAuditPersistenceService auditService,
            TrackingAlertService alertService,
            MosquittoDynamicSecurityClient brokerClient) {
        this.assignmentRepository = assignmentRepository;
        this.assignmentService = assignmentService;
        this.replacementLogRepository = replacementLogRepository;
        this.deviceRepository = deviceRepository;
        this.credentialRepository = credentialRepository;
        this.accessRepository = accessRepository;
        this.auditService = auditService;
        this.alertService = alertService;
        this.brokerClient = brokerClient;
    }

    @Transactional
    public TrackerAssignment replace(
            UUID oldAssignmentId,
            String newDeviceCode,
            TrackingPrincipal actor,
            String reason) {
        if (actor == null || !actor.hasRole("TOUR_GUIDE")) {
            throw denied("Tour guide role is required for device replacement");
        }
        if (reason == null || reason.isBlank()) {
            throw new AppException("TRK_REPLACEMENT_REASON_REQUIRED",
                    "Replacement reason is required", HttpStatus.BAD_REQUEST);
        }
        TrackerAssignment oldAssignment = assignmentRepository.findLockedById(oldAssignmentId)
                .filter(TrackerAssignment::isActive)
                .orElseThrow(() -> new AppException(TrackingErrorCodes.QR_DEVICE_CODE_INVALID,
                        "Active tracker assignment was not found", HttpStatus.NOT_FOUND));
        if (!accessRepository.hasActiveStaffDuty(
                actor.accountId(), oldAssignment.getOperationPlanId(), "TOUR_GUIDE")) {
            throw denied("Tour guide is not assigned to this operation");
        }
        GpsDevice newDevice = deviceRepository.findLockedByDeviceCode(newDeviceCode)
                .orElseThrow(() -> new AppException(TrackingErrorCodes.QR_DEVICE_CODE_INVALID,
                        "Replacement device was not found", HttpStatus.BAD_REQUEST));
        validateReplacementDevice(newDevice);
        if (assignmentRepository.existsByDeviceAndActiveTrue(newDevice)) {
            throw new AppException(TrackingErrorCodes.DEVICE_ALREADY_ASSIGNED,
                    "Replacement device is already assigned", HttpStatus.CONFLICT);
        }

        Instant now = Instant.now();
        oldAssignment.setActive(false);
        oldAssignment.setReplaced(true);
        oldAssignment.setReplacedAt(now);
        assignmentRepository.save(oldAssignment);

        GpsDevice oldDevice = oldAssignment.getDevice();
        oldDevice.setTrackerState(TrackerState.REPLACED);
        oldDevice.setCredentialStatus(DeviceCredentialStatus.REVOKED);
        oldDevice.setProvisioningStatus(DeviceProvisioningStatus.REVOKED);
        credentialRepository.findByDeviceAndStatusIn(oldDevice,
                        List.of(DeviceCredentialStatus.ACTIVE, DeviceCredentialStatus.ROTATED))
                .forEach(credential -> {
                    credential.setStatus(DeviceCredentialStatus.REVOKED);
                    credential.setRevokedAt(now);
                    credential.setGraceExpiresAt(now);
                    credential.setBrokerSyncStatus(brokerClient.isEnabled()
                            ? BrokerSyncStatus.PENDING
                            : BrokerSyncStatus.NOT_REQUIRED);
                    credential.setBrokerSyncNextAttemptAt(brokerClient.isEnabled() ? now : null);
                });
        credentialRepository.flush();
        deviceRepository.save(oldDevice);

        TrackerAssignment newAssignment = assignmentService.assignReplacement(newDeviceCode, oldAssignment, actor);
        DeviceReplacementLog log = new DeviceReplacementLog();
        log.setOldAssignmentId(oldAssignment.getId());
        log.setNewAssignmentId(newAssignment.getId());
        log.setActorAccountId(actor.accountId());
        log.setReason(reason.trim());
        replacementLogRepository.save(log);

        auditService.record(actor.accountId(), actor.role(), oldAssignment.getOperationPlanId(),
                oldAssignment.getTargetType(), oldAssignment.getTargetId(), newAssignment.getId(),
                TrackingAuditAction.TRACKER_REPLACED, reason, "ALLOWED", null);
        alertService.openOrUpdate(oldAssignment.getOperationPlanId(), newAssignment.getId(), newDevice.getId(),
                TrackingAlertType.DEVICE_REPLACED, TrackingAlertSeverity.INFO,
                "GPS device replaced", "The tour guide replaced the assigned GPS device.",
                Map.of("oldAssignmentId", oldAssignmentId, "newAssignmentId", newAssignment.getId()), now);
        return newAssignment;
    }

    @Transactional(readOnly = true)
    public TrackerReplacementPreviewDto preview(
            UUID oldAssignmentId,
            String newDeviceCode,
            TrackingPrincipal actor) {
        if (actor == null || !actor.hasRole("TOUR_GUIDE")) {
            throw denied("Tour guide role is required for device replacement");
        }
        TrackerAssignment oldAssignment = assignmentRepository.findById(oldAssignmentId)
                .filter(TrackerAssignment::isActive)
                .orElseThrow(() -> new AppException(TrackingErrorCodes.QR_DEVICE_CODE_INVALID,
                        "Active tracker assignment was not found", HttpStatus.NOT_FOUND));
        if (!accessRepository.hasActiveStaffDuty(
                actor.accountId(), oldAssignment.getOperationPlanId(), "TOUR_GUIDE")) {
            throw denied("Tour guide is not assigned to this operation");
        }
        GpsDevice newDevice = deviceRepository.findByDeviceCode(newDeviceCode)
                .orElseThrow(() -> new AppException(TrackingErrorCodes.QR_DEVICE_CODE_INVALID,
                        "Replacement device was not found", HttpStatus.BAD_REQUEST));
        validateReplacementDevice(newDevice);
        if (assignmentRepository.existsByDeviceAndActiveTrue(newDevice)) {
            throw new AppException(TrackingErrorCodes.DEVICE_ALREADY_ASSIGNED,
                    "Replacement device is already assigned", HttpStatus.CONFLICT);
        }
        return new TrackerReplacementPreviewDto(
                oldAssignment.getId(),
                oldAssignment.getDevice().getDeviceCode(),
                newDevice.getDeviceCode(),
                oldAssignment.getOperationPlanId(),
                oldAssignment.getOperationVehicleId(),
                oldAssignment.getTargetType(),
                true);
    }

    private void validateReplacementDevice(GpsDevice device) {
        if (device.getCredentialStatus() != DeviceCredentialStatus.ACTIVE
                || device.getProvisioningStatus() != DeviceProvisioningStatus.READY) {
            throw new AppException(TrackingErrorCodes.DEVICE_NOT_READY,
                    "Replacement device is not ready", HttpStatus.CONFLICT);
        }
    }

    private AppException denied(String message) {
        return new AppException(TrackingErrorCodes.LOCATION_SCOPE_DENIED, message, HttpStatus.FORBIDDEN);
    }
}
