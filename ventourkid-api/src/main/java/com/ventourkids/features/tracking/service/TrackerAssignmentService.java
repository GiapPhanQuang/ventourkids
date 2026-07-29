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
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrackerAssignmentService {

    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final GpsDeviceRepository gpsDeviceRepository;
    private final com.ventourkids.features.authorization.service.ConsentGateService consentGateService;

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
        guardDeviceAvailable(device);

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
            if (!consentGateService.isAuthorized(
                    request.getOperationPlanId(),
                    rosterStudentId,
                    com.ventourkids.features.authorization.entity.AuthorizationScope.INDIVIDUAL_TRACKER)) {
                throw new IllegalArgumentException(
                        "SELECTED_STUDENT requires INDIVIDUAL_TRACKER authorization record for this tour");
            }
        }

        // Deactivate previous active assignment for this device if exists (legacy rows).
        trackerAssignmentRepository.findByDeviceIdAndActiveTrue(device.getId())
                .ifPresent(existing -> {
                    existing.setActive(false);
                    trackerAssignmentRepository.save(existing);
                });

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

        assignment = trackerAssignmentRepository.save(assignment);

        device.setTrackerState("ACTIVE");
        gpsDeviceRepository.save(device);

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

        gpsDeviceRepository.findById(assignment.getDeviceId()).ifPresent(device -> {
            device.setTrackerState("UNASSIGNED");
            gpsDeviceRepository.save(device);
        });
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

    private void guardDeviceAvailable(GpsDevice device) {
        if (!"UNASSIGNED".equalsIgnoreCase(device.getTrackerState())) {
            throw new IllegalArgumentException(
                    "Device is not available for assignment (state: " + device.getTrackerState()
                            + "). Unassign it first or use the replace endpoint.");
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
