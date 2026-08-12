package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.DeviceDto.*;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.management.gpsdevice.service.TrackerService;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrackerAssignmentService {

    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final GpsDeviceRepository gpsDeviceRepository;
    private final TrackerService trackerService;
    private final OperationVehicleRepository operationVehicleRepository;

    @Transactional
    public TrackerAssignmentResponse assignTracker(AssignTrackerRequest request, UUID assignedByAccountId) {
        GpsDevice device = resolveDevice(request);

        UUID rosterStudentId = request.getRosterStudentId();
        UUID operationVehicleId = request.getOperationVehicleId();
        if (rosterStudentId == null && "SELECTED_STUDENT".equalsIgnoreCase(request.getTargetType())
                && request.getTargetId() != null) {
            rosterStudentId = request.getTargetId();
        }
        if (operationVehicleId == null && "VEHICLE".equalsIgnoreCase(request.getTargetType())
                && request.getTargetId() != null) {
            operationVehicleId = request.getTargetId();
        }

        validateConcreteTarget(request.getTargetType(), operationVehicleId, rosterStudentId);
        guardTargetAlreadyAssigned(request.getTargetType(), operationVehicleId, rosterStudentId);

        if ("SELECTED_STUDENT".equalsIgnoreCase(request.getTargetType())) {
            if (request.getSelectedTrackerReason() == null || request.getSelectedTrackerReason().isBlank()) {
                throw new IllegalArgumentException("SELECTED_STUDENT requires selectedTrackerReason");
            }
            if (!Boolean.TRUE.equals(request.getSchoolConfirmedAuthorization())) {
                throw new IllegalArgumentException("SELECTED_STUDENT requires schoolConfirmedAuthorization=true");
            }
            if (request.getOperationPlanId() == null || rosterStudentId == null) {
                throw new IllegalArgumentException(
                        "SELECTED_STUDENT requires operationPlanId and rosterStudentId");
            }
            guardSelectedStudentDeviceAvailable(device, request.getOperationPlanId());
        } else {
            // Deactivate any prior active row for this device and flush BEFORE insert so the
            // partial unique index uq_tracker_assignments_active_device is free in this transaction.
            // Also free registry IN_USE so replace/reassign can proceed.
            trackerAssignmentRepository.deactivateActiveByDeviceId(device.getId(), Instant.now());
            trackerService.markAvailableAfterRelease(device.getId());
        }

        guardDeviceAvailable(device.getId());

        TrackerAssignment assignment = TrackerAssignment.builder()
                .deviceId(device.getId())
                .operationPlanId(request.getOperationPlanId())
                .targetType(request.getTargetType())
                .operationVehicleId(operationVehicleId)
                .rosterStudentId(rosterStudentId)
                .targetId(request.getTargetId() != null ? request.getTargetId()
                        : (operationVehicleId != null ? operationVehicleId : rosterStudentId))
                .assignedByAccountId(assignedByAccountId)
                .selectedTrackerReason(request.getSelectedTrackerReason())
                .schoolConfirmedAuthorization(request.getSchoolConfirmedAuthorization() == null
                        || request.getSchoolConfirmedAuthorization())
                .active(true)
                .replaced(false)
                .assignedAt(Instant.now())
                .geofenceStates("{}")
                .etaByCheckpoint("{}")
                .build();

        assignment = trackerAssignmentRepository.saveAndFlush(assignment);
        trackerService.markInUseForAssignment(device.getId());

        return mapToResponse(assignment, device.getDeviceCode());
    }

    private GpsDevice resolveDevice(AssignTrackerRequest request) {
        if (request.getDeviceId() != null) {
            return gpsDeviceRepository.findById(request.getDeviceId())
                    .orElseThrow(() -> new IllegalArgumentException("Device not found: " + request.getDeviceId()));
        }
        if (request.getDeviceCode() != null && !request.getDeviceCode().isBlank()) {
            return gpsDeviceRepository.findByDeviceCode(request.getDeviceCode().trim())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Device not found: " + request.getDeviceCode()));
        }
        throw new IllegalArgumentException("deviceId or deviceCode is required");
    }

    @Transactional
    public void unassignTracker(UUID assignmentId) {
        TrackerAssignment assignment = trackerAssignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found: " + assignmentId));
        assignment.setActive(false);
        trackerAssignmentRepository.save(assignment);

        boolean stillActive = trackerAssignmentRepository.findByDeviceIdAndActiveTrue(assignment.getDeviceId())
                .isPresent();
        if (!stillActive) {
            trackerService.markAvailableAfterRelease(assignment.getDeviceId());
        }
    }

    public List<TrackerAssignmentResponse> getAssignmentsByOperationPlan(UUID operationPlanId) {
        return trackerAssignmentRepository.findByOperationPlanId(operationPlanId).stream()
                .map(a -> {
                    String code = gpsDeviceRepository.findById(a.getDeviceId())
                            .map(GpsDevice::getDeviceCode).orElse("");
                    return mapToResponse(a, code);
                })
                .collect(Collectors.toList());
    }

    private TrackerAssignmentResponse mapToResponse(TrackerAssignment a, String deviceCode) {
        return TrackerAssignmentResponse.builder()
                .assignmentId(a.getId())
                .deviceId(a.getDeviceId())
                .deviceCode(deviceCode)
                .operationPlanId(a.getOperationPlanId())
                .targetType(a.getTargetType())
                .operationVehicleId(a.getOperationVehicleId())
                .rosterStudentId(a.getRosterStudentId())
                .active(a.isActive())
                .replaced(a.isReplaced())
                .lastLocationJson(a.getLastLocation())
                .assignedAt(a.getAssignedAt())
                .build();
    }

    private void guardSelectedStudentDeviceAvailable(GpsDevice device, UUID operationPlanId) {
        UUID deviceId = device.getId();
        String deviceCode = device.getDeviceCode();

        try {
            var tracker = trackerService.findById(deviceId);
            if (tracker.status() == com.ventourkids.management.gpsdevice.entity.TrackerStatus.IN_USE) {
                throw new IllegalArgumentException(
                        "Device is assigned to a vehicle or another target (IN_USE). "
                                + "Unassign it from the vehicle first.");
            }
        } catch (com.ventourkids.common.exception.AppException ex) {
            if ("IN_USE".equalsIgnoreCase(device.getDeviceStatus())) {
                throw new IllegalArgumentException(
                        "Device is assigned to a vehicle or another target (IN_USE). "
                                + "Unassign it from the vehicle first.");
            }
        }

        trackerAssignmentRepository.findByDeviceIdAndActiveTrue(deviceId).ifPresent(existing -> {
            if ("VEHICLE".equalsIgnoreCase(existing.getTargetType())) {
                throw new IllegalArgumentException(
                        "Device is actively assigned to a vehicle. Unassign it from the vehicle first.");
            }
            throw new IllegalArgumentException(
                    "Device is actively assigned to another target. Unassign it first.");
        });

        if (operationPlanId != null && deviceCode != null && !deviceCode.isBlank()
                && operationVehicleRepository.existsByOperationPlanIdAndTrackerDeviceCodeIgnoreCase(
                        operationPlanId, deviceCode.trim())) {
            throw new IllegalArgumentException(
                    "Device is reserved for a vehicle in this operation plan. "
                            + "Choose another device or clear the vehicle tracker first.");
        }
    }

    private void guardDeviceAvailable(UUID deviceId) {
        try {
            var tracker = trackerService.findById(deviceId);
            if (tracker.status() != com.ventourkids.management.gpsdevice.entity.TrackerStatus.AVAILABLE) {
                throw new IllegalArgumentException(
                        "Device is not available for assignment (state: " + tracker.status()
                                + "). Unassign it first or use the replace endpoint.");
            }
        } catch (com.ventourkids.common.exception.AppException ex) {
            // Fallback for devices not yet mirrored in registry service reads.
            GpsDevice device = gpsDeviceRepository.findById(deviceId)
                    .orElseThrow(() -> new IllegalArgumentException("Device not found: " + deviceId));
            if (!"AVAILABLE".equalsIgnoreCase(device.getDeviceStatus())) {
                throw new IllegalArgumentException(
                        "Device is not available for assignment (state: " + device.getDeviceStatus()
                                + "). Unassign it first or use the replace endpoint.");
            }
        }
    }

    private void guardTargetAlreadyAssigned(String targetType, UUID operationVehicleId, UUID rosterStudentId) {
        if ("VEHICLE".equalsIgnoreCase(targetType) && operationVehicleId != null) {
            List<TrackerAssignment> existing = trackerAssignmentRepository
                    .findByOperationVehicleIdAndActiveTrue(operationVehicleId);
            if (!existing.isEmpty()) {
                throw new IllegalArgumentException(
                        "Vehicle already has an active tracker assignment. Unassign it first or use the replace endpoint.");
            }
        } else if ("SELECTED_STUDENT".equalsIgnoreCase(targetType) && rosterStudentId != null) {
            trackerAssignmentRepository.findByRosterStudentIdAndActiveTrue(rosterStudentId)
                    .ifPresent(a -> {
                        throw new IllegalArgumentException(
                                "Student already has an active tracker assignment. Unassign it first or use the replace endpoint.");
                    });
        }
    }

    private void validateConcreteTarget(String targetType, UUID operationVehicleId, UUID rosterStudentId) {
        if (targetType == null || targetType.isBlank()) {
            throw new IllegalArgumentException("targetType is required");
        }
        switch (targetType.trim().toUpperCase()) {
            case "VEHICLE" -> {
                if (operationVehicleId == null || rosterStudentId != null) {
                    throw new IllegalArgumentException("VEHICLE requires operationVehicleId and null rosterStudentId");
                }
            }
            case "SELECTED_STUDENT" -> {
                if (rosterStudentId == null || operationVehicleId != null) {
                    throw new IllegalArgumentException("SELECTED_STUDENT requires rosterStudentId and null operationVehicleId");
                }
            }
            case "GROUP" -> {
                if (operationVehicleId != null || rosterStudentId != null) {
                    throw new IllegalArgumentException("GROUP requires null operationVehicleId and rosterStudentId");
                }
            }
            default -> throw new IllegalArgumentException("Unsupported targetType: " + targetType);
        }
    }
}
