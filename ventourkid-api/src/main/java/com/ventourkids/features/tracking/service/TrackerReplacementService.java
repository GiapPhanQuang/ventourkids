package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.DeviceDto.*;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrackerReplacementService {

    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final GpsDeviceRepository gpsDeviceRepository;
    private final DeviceQrCodeService qrCodeService;
    private final TourGuideProfileRepository tourGuideProfiles;
    private final OperationVehicleRepository operationVehicles;
    private final OperationVehicleRosterRepository operationVehicleRosters;

    @Transactional
    public TrackerAssignmentResponse replaceTracker(ReplaceTrackerRequest request, UUID actorAccountId) {
        TrackerAssignment oldAssignment = trackerAssignmentRepository.findById(request.getCurrentAssignmentId())
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found: " + request.getCurrentAssignmentId()));
        assertGuideOwnsTarget(oldAssignment, actorAccountId);

        UUID targetDeviceId = request.getNewDeviceId();
        if (targetDeviceId == null && request.getQrCodeToken() != null) {
            GpsDevice scannedDevice = resolveReplacementDevice(request.getQrCodeToken());
            targetDeviceId = scannedDevice.getId();
        }

        if (targetDeviceId == null) {
            throw new IllegalArgumentException("New device ID or valid QR code token is required");
        }

        final UUID newDeviceId = targetDeviceId;
        GpsDevice newDevice = gpsDeviceRepository.findById(newDeviceId)
                .orElseThrow(() -> new IllegalArgumentException("New device not found: " + newDeviceId));
        TrackerAssignment backupAssignment = trackerAssignmentRepository.findByDeviceIdAndActiveTrue(newDeviceId)
                .filter(a -> TrackerBackupCustodyService.TARGET_TYPE.equals(a.getTargetType()))
                .orElseThrow(() -> new IllegalArgumentException("Scanned device was not handed over as your backup device"));
        UUID guideProfileId = tourGuideProfiles.findByAccount_Id(actorAccountId)
                .orElseThrow(() -> new IllegalArgumentException("Only the assigned tour guide may replace a tracker")).getId();
        if (!oldAssignment.getOperationPlanId().equals(backupAssignment.getOperationPlanId())
                || !guideProfileId.equals(backupAssignment.getTargetId())) {
            throw new IllegalArgumentException("Scanned backup device belongs to a different tour guide or tour");
        }

        // Mark old assignment replaced & inactive
        oldAssignment.setActive(false);
        oldAssignment.setReplaced(true);
        oldAssignment.setReplacedAt(Instant.now());
        trackerAssignmentRepository.save(oldAssignment);

        // A field failure is inspectable and repairable; do not retire an asset automatically.
        gpsDeviceRepository.findById(oldAssignment.getDeviceId()).ifPresent(oldDev -> {
            oldDev.setDeviceStatus("MAINTENANCE");
            oldDev.setSignalStatus("UNKNOWN");
            gpsDeviceRepository.save(oldDev);
        });

        // Consume the custody assignment and release the partial unique index before assigning its device.
        backupAssignment.setActive(false);
        trackerAssignmentRepository.saveAndFlush(backupAssignment);

        // Create new replacement assignment carrying over lastLocation and geofenceStates.
        TrackerAssignment newAssignment = TrackerAssignment.builder()
                .deviceId(newDevice.getId())
                .operationPlanId(oldAssignment.getOperationPlanId())
                .targetType(oldAssignment.getTargetType())
                .operationVehicleId(oldAssignment.getOperationVehicleId())
                .rosterStudentId(oldAssignment.getRosterStudentId())
                .targetId(oldAssignment.getTargetId())
                .assignedByAccountId(actorAccountId)
                .selectedTrackerReason("REPLACEMENT: " + (request.getReplacementReason() != null ? request.getReplacementReason() : "Equipment failure"))
                .schoolConfirmedAuthorization(oldAssignment.isSchoolConfirmedAuthorization())
                .active(true)
                .replaced(false)
                .assignedAt(Instant.now())
                .lastLocation(oldAssignment.getLastLocation())
                .geofenceStates(oldAssignment.getGeofenceStates() != null ? oldAssignment.getGeofenceStates() : "{}")
                .build();

        newAssignment = trackerAssignmentRepository.saveAndFlush(newAssignment);

        newDevice.setDeviceStatus("IN_USE");
        gpsDeviceRepository.save(newDevice);

        return TrackerAssignmentResponse.builder()
                .assignmentId(newAssignment.getId())
                .deviceId(newDevice.getId())
                .deviceCode(newDevice.getDeviceCode())
                .operationPlanId(newAssignment.getOperationPlanId())
                .targetType(newAssignment.getTargetType())
                .operationVehicleId(newAssignment.getOperationVehicleId())
                .rosterStudentId(newAssignment.getRosterStudentId())
                .active(true)
                .replaced(false)
                .lastLocationJson(newAssignment.getLastLocation())
                .assignedAt(newAssignment.getAssignedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> previewReplacement(ReplaceTrackerRequest request, UUID actorAccountId) {
        TrackerAssignment oldAssignment = trackerAssignmentRepository.findById(request.getCurrentAssignmentId())
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found: " + request.getCurrentAssignmentId()));
        assertGuideOwnsTarget(oldAssignment, actorAccountId);
        UUID targetDeviceId = request.getNewDeviceId();
        if (targetDeviceId == null && request.getQrCodeToken() != null) {
            GpsDevice scannedDevice = resolveReplacementDevice(request.getQrCodeToken());
            targetDeviceId = scannedDevice.getId();
        }
        if (targetDeviceId == null) {
            throw new IllegalArgumentException("New device ID or valid QR code token is required");
        }
        final UUID resolvedDeviceId = targetDeviceId;
        GpsDevice newDevice = gpsDeviceRepository.findById(resolvedDeviceId)
                .orElseThrow(() -> new IllegalArgumentException("New device not found: " + resolvedDeviceId));
        GpsDevice oldDevice = gpsDeviceRepository.findById(oldAssignment.getDeviceId()).orElse(null);
        TrackerAssignment custody = trackerAssignmentRepository.findByDeviceIdAndActiveTrue(newDevice.getId()).orElse(null);
        UUID guideProfileId = tourGuideProfiles.findByAccount_Id(actorAccountId).map(p -> p.getId()).orElse(null);
        String rejectionReason = null;
        if (custody == null || !TrackerBackupCustodyService.TARGET_TYPE.equals(custody.getTargetType())) {
            rejectionReason = "Thiết bị chưa được bàn giao làm GPS dự phòng";
        } else if (!oldAssignment.getOperationPlanId().equals(custody.getOperationPlanId())) {
            rejectionReason = "GPS dự phòng thuộc tour khác";
        } else if (guideProfileId == null || !guideProfileId.equals(custody.getTargetId())) {
            rejectionReason = "GPS dự phòng được bàn giao cho HDV khác";
        } else if (!"IN_USE".equalsIgnoreCase(newDevice.getDeviceStatus())) {
            rejectionReason = "GPS dự phòng không còn sẵn sàng";
        }
        return Map.of(
                "assignmentId", oldAssignment.getId(),
                "currentDeviceId", oldAssignment.getDeviceId(),
                "currentDeviceCode", oldDevice != null ? oldDevice.getDeviceCode() : "",
                "newDeviceId", newDevice.getId(),
                "newDeviceCode", newDevice.getDeviceCode(),
                "newDeviceState", newDevice.getDeviceStatus(),
                "compatible", rejectionReason == null,
                "rejectionReason", rejectionReason == null ? "" : rejectionReason
        );
    }

    /**
     * Replacement scans may contain either a signed device QR token or the
     * provisioning payload (deviceCode:credentialRef) generated by the registry.
     */
    private GpsDevice resolveReplacementDevice(String qrPayload) {
        return qrCodeService.resolveFromScan(qrPayload)
                .orElseThrow(() -> new AppException(
                        "TRACKER_REPLACEMENT_INVALID_QR",
                        "QR thiết bị không hợp lệ hoặc chưa được đăng ký",
                        HttpStatus.BAD_REQUEST));
    }

    private void assertGuideOwnsTarget(TrackerAssignment assignment, UUID actorAccountId) {
        UUID guideProfileId = tourGuideProfiles.findByAccount_Id(actorAccountId)
                .orElseThrow(() -> new IllegalArgumentException("Only the assigned tour guide may replace a tracker")).getId();
        UUID vehicleId = assignment.getOperationVehicleId();
        if (vehicleId == null && assignment.getRosterStudentId() != null) {
            vehicleId = operationVehicleRosters.findFirstByOperationPlanIdAndRosterStudentIdAndActiveTrue(
                    assignment.getOperationPlanId(), assignment.getRosterStudentId())
                    .map(r -> r.getOperationVehicleId()).orElse(null);
        }
        if (vehicleId == null || operationVehicles.findById(vehicleId)
                .filter(v -> assignment.getOperationPlanId().equals(v.getOperationPlanId()))
                .filter(v -> guideProfileId.equals(v.getTourGuideProfileId())).isEmpty()) {
            throw new IllegalArgumentException("Guide may only replace GPS for their assigned vehicle or student");
        }
    }
}
