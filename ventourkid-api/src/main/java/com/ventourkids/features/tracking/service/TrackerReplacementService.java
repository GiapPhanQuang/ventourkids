package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.entity.DeviceReplacementLog;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackerState;
import com.ventourkids.features.tracking.repository.DeviceReplacementLogRepository;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class TrackerReplacementService {
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final TrackerAssignmentService trackerAssignmentService;
    private final DeviceReplacementLogRepository replacementLogRepository;
    private final GpsDeviceRepository gpsDeviceRepository;
    private final TrackingAuditService trackingAuditService;

    public TrackerReplacementService(
            TrackerAssignmentRepository trackerAssignmentRepository,
            TrackerAssignmentService trackerAssignmentService,
            DeviceReplacementLogRepository replacementLogRepository,
            GpsDeviceRepository gpsDeviceRepository,
            TrackingAuditService trackingAuditService) {
        this.trackerAssignmentRepository = trackerAssignmentRepository;
        this.trackerAssignmentService = trackerAssignmentService;
        this.replacementLogRepository = replacementLogRepository;
        this.gpsDeviceRepository = gpsDeviceRepository;
        this.trackingAuditService = trackingAuditService;
    }

    @Transactional
    public TrackerAssignment replace(UUID oldAssignmentId, String newDeviceCode, UUID actorAccountId, String reason) {
        TrackerAssignment oldAssignment = trackerAssignmentRepository.findById(oldAssignmentId)
                .orElseThrow(() -> new AppException(
                        TrackingErrorCodes.QR_DEVICE_CODE_INVALID,
                        "Old tracker assignment is invalid",
                        HttpStatus.BAD_REQUEST));
        oldAssignment.setActive(false);
        oldAssignment.setReplaced(true);
        oldAssignment.setReplacedAt(Instant.now());
        oldAssignment.getDevice().setTrackerState(TrackerState.REPLACED);
        gpsDeviceRepository.save(oldAssignment.getDevice());
        trackerAssignmentRepository.save(oldAssignment);

        TrackerAssignment newAssignment = trackerAssignmentService.assign(
                newDeviceCode,
                oldAssignment.getTargetType(),
                oldAssignment.getTargetId(),
                oldAssignment.getOperationPlanId(),
                oldAssignment.getSelectedTrackerReason(),
                oldAssignment.isSchoolConfirmedAuthorization());

        DeviceReplacementLog log = new DeviceReplacementLog();
        log.setOldAssignmentId(oldAssignment.getId());
        log.setNewAssignmentId(newAssignment.getId());
        log.setActorAccountId(actorAccountId);
        log.setReason(reason);
        replacementLogRepository.save(log);
        trackingAuditService.record(actorAccountId, null, "TRACKER_REPLACED", newAssignment.getId(), reason, "ALLOWED");
        return newAssignment;
    }
}
