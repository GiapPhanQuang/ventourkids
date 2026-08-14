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
 * Individual tracker telemetry remains the student's operational location regardless
 * of boarding attendance. Vehicle and student trackers are independent signals.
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
        return ProxyDecision.device();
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
        return ProxyDecision.device();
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
