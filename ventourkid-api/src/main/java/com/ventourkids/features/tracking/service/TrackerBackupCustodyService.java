package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.tracking.dto.TrackerBackupCustodyDto.BackupAssignmentResponse;
import com.ventourkids.features.tracking.dto.TrackerBackupCustodyDto.HandoverRequest;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.identity.repository.TourGuideProfileRepository;
import com.ventourkids.management.operationplan.entity.OperationPlanStatus;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.ventourkids.features.tracking.dto.TrackerBackupCustodyDto.AvailableBackupDeviceResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

@Service
@RequiredArgsConstructor
public class TrackerBackupCustodyService {
    public static final String TARGET_TYPE = "TOUR_GUIDE_BACKUP";
    public static final String CUSTODY_REASON = "BACKUP_CUSTODY";

    private final TrackerAssignmentRepository assignments;
    private final GpsDeviceRepository devices;
    private final OperationPlanRepository plans;
    private final OperationVehicleRepository vehicles;
    private final TourGuideProfileRepository tourGuideProfiles;

    @Transactional
    public List<BackupAssignmentResponse> handOver(HandoverRequest request, UUID actorAccountId) {
        if (request == null || request.operationPlanId() == null || request.tourGuideProfileId() == null
                || request.deviceIds() == null || request.deviceIds().isEmpty()) {
            throw new IllegalArgumentException("operationPlanId, tourGuideProfileId and at least one device are required");
        }
        var plan = plans.findLockedById(request.operationPlanId())
                .orElseThrow(() -> new IllegalArgumentException("Operation plan not found"));
        if (plan.getStatus() != OperationPlanStatus.READY && plan.getStatus() != OperationPlanStatus.IN_PROGRESS) {
            throw new IllegalArgumentException("Backup devices may only be handed over for READY or IN_PROGRESS plans");
        }
        boolean guideBelongsToPlan = vehicles.findByOperationPlanIdOrderByCreatedAtAsc(plan.getId()).stream()
                .anyMatch(v -> request.tourGuideProfileId().equals(v.getTourGuideProfileId()));
        if (!guideBelongsToPlan) throw new IllegalArgumentException("Tour guide is not assigned to this operation plan");

        return request.deviceIds().stream().distinct().map(deviceId -> {
            GpsDevice device = devices.findById(deviceId)
                    .orElseThrow(() -> new IllegalArgumentException("Device not found: " + deviceId));
            if (!"AVAILABLE".equalsIgnoreCase(device.getDeviceStatus())
                    || !"ACTIVE".equalsIgnoreCase(device.getCredentialStatus())
                    || !"READY".equalsIgnoreCase(device.getProvisioningStatus())
                    || assignments.findByDeviceIdAndActiveTrue(deviceId).isPresent()) {
                throw new IllegalArgumentException("Device is not available for backup custody: " + device.getDeviceCode());
            }
            Instant now = Instant.now();
            TrackerAssignment assignment = assignments.saveAndFlush(TrackerAssignment.builder()
                    .deviceId(deviceId).operationPlanId(plan.getId()).targetType(TARGET_TYPE)
                    .targetId(request.tourGuideProfileId()).assignedByAccountId(actorAccountId)
                    .selectedTrackerReason(CUSTODY_REASON).active(true).replaced(false)
                    .assignedAt(now).geofenceStates("{}").build());
            device.setDeviceStatus("IN_USE");
            devices.save(device);
            return new BackupAssignmentResponse(assignment.getId(), deviceId, device.getDeviceCode(), plan.getId(),
                    request.tourGuideProfileId(), true, now);
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<BackupAssignmentResponse> listForPlan(UUID operationPlanId) {
        return assignments.findByOperationPlanIdAndActiveTrue(operationPlanId).stream()
                .filter(a -> TARGET_TYPE.equals(a.getTargetType())).map(a -> new BackupAssignmentResponse(
                        a.getId(), a.getDeviceId(), devices.findById(a.getDeviceId()).map(GpsDevice::getDeviceCode).orElse(""),
                        a.getOperationPlanId(), a.getTargetId(), true, a.getAssignedAt())).toList();
    }

    @Transactional(readOnly = true)
    public List<BackupAssignmentResponse> listForGuide(UUID operationPlanId, UUID accountId) {
        UUID guideProfileId = tourGuideProfiles.findByAccount_Id(accountId)
                .orElseThrow(() -> new AppException(
                        "TRACKER_BACKUP_GUIDE_PROFILE_REQUIRED",
                        "Tour guide profile is required for backup custody",
                        HttpStatus.FORBIDDEN))
                .getId();
        return listForPlan(operationPlanId).stream()
                .filter(item -> guideProfileId.equals(item.tourGuideProfileId())).toList();
    }

    @Transactional(readOnly = true)
    public List<AvailableBackupDeviceResponse> listAvailableDevices() {
        return devices.search(null, "ACTIVE", "AVAILABLE", PageRequest.of(0, 100)).getContent().stream()
                .filter(device -> "READY".equalsIgnoreCase(device.getProvisioningStatus()))
                .filter(device -> assignments.findByDeviceIdAndActiveTrue(device.getId()).isEmpty())
                .map(device -> new AvailableBackupDeviceResponse(device.getId(), device.getDeviceCode(),
                        device.getBatteryLevel(), device.getSignalStatus()))
                .toList();
    }
}
