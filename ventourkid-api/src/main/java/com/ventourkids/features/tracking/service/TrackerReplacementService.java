package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.DeviceDto.*;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import lombok.RequiredArgsConstructor;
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

    @Transactional
    public TrackerAssignmentResponse replaceTracker(ReplaceTrackerRequest request, UUID actorAccountId) {
        TrackerAssignment oldAssignment = trackerAssignmentRepository.findById(request.getCurrentAssignmentId())
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found: " + request.getCurrentAssignmentId()));

        UUID targetDeviceId = request.getNewDeviceId();
        if (targetDeviceId == null && request.getQrCodeToken() != null) {
            GpsDevice scannedDevice = qrCodeService.parseAndValidateQrToken(request.getQrCodeToken())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid QR code token for replacement"));
            targetDeviceId = scannedDevice.getId();
        }

        if (targetDeviceId == null) {
            throw new IllegalArgumentException("New device ID or valid QR code token is required");
        }

        final UUID newDeviceId = targetDeviceId;
        GpsDevice newDevice = gpsDeviceRepository.findById(newDeviceId)
                .orElseThrow(() -> new IllegalArgumentException("New device not found: " + newDeviceId));

        // Mark old assignment replaced & inactive
        oldAssignment.setActive(false);
        oldAssignment.setReplaced(true);
        oldAssignment.setReplacedAt(Instant.now());
        trackerAssignmentRepository.save(oldAssignment);

        // Update old device state to REPLACED
        gpsDeviceRepository.findById(oldAssignment.getDeviceId()).ifPresent(oldDev -> {
            oldDev.setDeviceStatus("RETIRED");
            oldDev.setSignalStatus("UNKNOWN");
            gpsDeviceRepository.save(oldDev);
        });

        // Deactivate any active assignment for new device
        trackerAssignmentRepository.findByDeviceIdAndActiveTrue(newDeviceId).ifPresent(existing -> {
            existing.setActive(false);
            trackerAssignmentRepository.save(existing);
        });

        // Create new replacement assignment carrying over lastLocation, geofenceStates, etaByCheckpoint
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
                .etaByCheckpoint(oldAssignment.getEtaByCheckpoint() != null ? oldAssignment.getEtaByCheckpoint() : "{}")
                .build();

        newAssignment = trackerAssignmentRepository.save(newAssignment);

        newDevice.setDeviceStatus("AVAILABLE");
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
    public Map<String, Object> previewReplacement(ReplaceTrackerRequest request) {
        TrackerAssignment oldAssignment = trackerAssignmentRepository.findById(request.getCurrentAssignmentId())
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found: " + request.getCurrentAssignmentId()));
        UUID targetDeviceId = request.getNewDeviceId();
        if (targetDeviceId == null && request.getQrCodeToken() != null) {
            GpsDevice scannedDevice = qrCodeService.parseAndValidateQrToken(request.getQrCodeToken())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid QR code token for replacement"));
            targetDeviceId = scannedDevice.getId();
        }
        if (targetDeviceId == null) {
            throw new IllegalArgumentException("New device ID or valid QR code token is required");
        }
        final UUID resolvedDeviceId = targetDeviceId;
        GpsDevice newDevice = gpsDeviceRepository.findById(resolvedDeviceId)
                .orElseThrow(() -> new IllegalArgumentException("New device not found: " + resolvedDeviceId));
        GpsDevice oldDevice = gpsDeviceRepository.findById(oldAssignment.getDeviceId()).orElse(null);
        return Map.of(
                "assignmentId", oldAssignment.getId(),
                "currentDeviceId", oldAssignment.getDeviceId(),
                "currentDeviceCode", oldDevice != null ? oldDevice.getDeviceCode() : "",
                "newDeviceId", newDevice.getId(),
                "newDeviceCode", newDevice.getDeviceCode(),
                "newDeviceState", newDevice.getDeviceStatus(),
                "compatible", !"RETIRED".equalsIgnoreCase(newDevice.getDeviceStatus())
                        && !"REVOKED".equalsIgnoreCase(newDevice.getProvisioningStatus())
        );
    }
}
