package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.attendance.repository.AttendanceBoardingStateRepository;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Resolves a selected student's operational location from attendance, not GPS proximity.
 * A PRESENT boarding record makes the vehicle tracker authoritative; a later alighting
 * record (or any non-PRESENT correction) returns the student to their personal tracker.
 * Raw device telemetry remains available for audit, but is not used as the operational
 * student location while the student is marked on the vehicle.
 */
@Service
@RequiredArgsConstructor
public class StudentVehicleLocationProxyService {

    public static final String LOCATION_SOURCE_DEVICE = "DEVICE";
    public static final String LOCATION_SOURCE_VEHICLE_PROXY = "VEHICLE_PROXY";

    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final AttendanceBoardingStateRepository attendanceBoardingStateRepository;
    private final ObjectMapper objectMapper;

    public record LatLng(BigDecimal latitude, BigDecimal longitude) {}

    public record ProxyDecision(
            boolean proxy,
            UUID coLocatedVehicleId,
            LatLng vehicleCoordinates,
            String vehicleSignalStatus
    ) {
        public static ProxyDecision device() {
            return new ProxyDecision(false, null, null, null);
        }
    }

    public ProxyDecision resolve(TrackerAssignment studentAssignment) {
        if (!isSelectedStudent(studentAssignment) || studentAssignment.getOperationPlanId() == null) {
            return ProxyDecision.device();
        }
        return resolveWithContext(studentAssignment, loadPlanContext(studentAssignment.getOperationPlanId()));
    }

    public PlanContext loadPlanContext(UUID operationPlanId) {
        Map<UUID, TrackerAssignment> vehicleAssignments = new HashMap<>();
        for (TrackerAssignment assignment : trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId)) {
            if ("VEHICLE".equalsIgnoreCase(assignment.getTargetType())
                    && assignment.getOperationVehicleId() != null) {
                vehicleAssignments.put(assignment.getOperationVehicleId(), assignment);
            }
        }

        return new PlanContext(vehicleAssignments,
                attendanceBoardingStateRepository.findBoardedStudentVehicleIds(operationPlanId));
    }

    public ProxyDecision resolveWithContext(TrackerAssignment studentAssignment, PlanContext context) {
        if (!isSelectedStudent(studentAssignment)) {
            return ProxyDecision.device();
        }
        UUID vehicleId = context.boardedStudentVehicleIds().get(studentAssignment.getRosterStudentId());
        if (vehicleId == null) {
            return ProxyDecision.device();
        }
        TrackerAssignment vehicleAssignment = context.vehicleAssignments().get(vehicleId);
        if (vehicleAssignment == null) {
            return ProxyDecision.device();
        }
        Optional<LatLng> vehicleCoords = parseLatLng(vehicleAssignment.getLastLocation());
        if (vehicleCoords.isEmpty()) {
            return ProxyDecision.device();
        }

        return new ProxyDecision(true, vehicleId, vehicleCoords.get(), signalStatus(vehicleAssignment.getLastLocation()));
    }

    private static boolean isSelectedStudent(TrackerAssignment assignment) {
        return assignment != null
                && "SELECTED_STUDENT".equalsIgnoreCase(assignment.getTargetType())
                && assignment.getRosterStudentId() != null;
    }

    private String signalStatus(String lastLocationJson) {
        try {
            JsonNode node = objectMapper.readTree(lastLocationJson);
            return node.hasNonNull("signalStatus") ? node.get("signalStatus").asText("UNKNOWN") : "UNKNOWN";
        } catch (Exception ignored) {
            return "UNKNOWN";
        }
    }

    public Optional<LatLng> parseLatLng(String lastLocationJson) {
        if (lastLocationJson == null || lastLocationJson.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode node = objectMapper.readTree(lastLocationJson);
            if (!node.hasNonNull("latitude") || !node.hasNonNull("longitude")) {
                return Optional.empty();
            }
            return Optional.of(new LatLng(node.get("latitude").decimalValue(), node.get("longitude").decimalValue()));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public record PlanContext(
            Map<UUID, TrackerAssignment> vehicleAssignments,
            Map<UUID, UUID> boardedStudentVehicleIds
    ) {}
}
