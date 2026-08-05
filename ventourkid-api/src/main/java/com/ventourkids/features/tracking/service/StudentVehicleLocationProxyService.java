package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * When a SELECTED_STUDENT tracker is on their assigned bus, map/SSE display uses the
 * vehicle GPS instead of the student device GPS. Raw student telemetry is still ingested.
 */
@Service
@RequiredArgsConstructor
public class StudentVehicleLocationProxyService {

    public static final String LOCATION_SOURCE_DEVICE = "DEVICE";
    public static final String LOCATION_SOURCE_VEHICLE_PROXY = "VEHICLE_PROXY";
    public static final double ON_VEHICLE_PROXIMITY_METERS = 100.0;

    private static final Set<String> ON_VEHICLE_JOURNEY_STATUSES = Set.of(
            "BOARDING", "IN_TRANSIT", "AT_CHECKPOINT");

    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final VehicleJourneyRepository vehicleJourneyRepository;
    private final TrackingAlertRepository trackingAlertRepository;
    private final GeoMath geoMath;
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
        if (studentAssignment == null
                || !"SELECTED_STUDENT".equalsIgnoreCase(studentAssignment.getTargetType())
                || studentAssignment.getRosterStudentId() == null
                || studentAssignment.getOperationPlanId() == null) {
            return ProxyDecision.device();
        }
        PlanContext context = loadPlanContext(studentAssignment.getOperationPlanId());
        return resolveWithContext(studentAssignment, context);
    }

    public PlanContext loadPlanContext(UUID operationPlanId) {
        Map<UUID, UUID> studentToVehicle = new HashMap<>();
        for (OperationVehicleRoster row : vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(operationPlanId)) {
            studentToVehicle.put(row.getRosterStudentId(), row.getOperationVehicleId());
        }

        Map<UUID, TrackerAssignment> vehicleAssignments = new HashMap<>();
        for (TrackerAssignment assignment : trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId)) {
            if ("VEHICLE".equalsIgnoreCase(assignment.getTargetType())
                    && assignment.getOperationVehicleId() != null) {
                vehicleAssignments.put(assignment.getOperationVehicleId(), assignment);
            }
        }

        Map<UUID, String> journeyStatusByVehicle = new HashMap<>();
        for (UUID vehicleId : vehicleAssignments.keySet()) {
            vehicleJourneyRepository.findByOperationVehicleId(vehicleId).stream()
                    .filter(j -> j.getStatus() != null
                            && !List.of("COMPLETED", "CANCELLED", "ARRIVED").contains(j.getStatus()))
                    .findFirst()
                    .map(VehicleJourney::getStatus)
                    .ifPresent(status -> journeyStatusByVehicle.put(vehicleId, status));
        }

        Set<UUID> openSeparationAssignmentIds = new HashSet<>();
        for (TrackingAlert alert : trackingAlertRepository.findByOperationPlanIdAndStatus(operationPlanId, "OPEN")) {
            if ("STUDENT_SEPARATION".equalsIgnoreCase(alert.getAlertType())
                    && alert.getAssignmentId() != null) {
                openSeparationAssignmentIds.add(alert.getAssignmentId());
            }
        }

        return new PlanContext(studentToVehicle, vehicleAssignments, journeyStatusByVehicle, openSeparationAssignmentIds);
    }

    public ProxyDecision resolveWithContext(TrackerAssignment studentAssignment, PlanContext context) {
        if (studentAssignment == null
                || !"SELECTED_STUDENT".equalsIgnoreCase(studentAssignment.getTargetType())
                || studentAssignment.getRosterStudentId() == null) {
            return ProxyDecision.device();
        }

        UUID vehicleId = context.studentToVehicle().get(studentAssignment.getRosterStudentId());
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

        boolean openSeparation = context.openSeparationAssignmentIds().contains(studentAssignment.getId());
        String journeyStatus = context.journeyStatusByVehicle().get(vehicleId);
        boolean journeyOnVehicle = journeyStatus != null && ON_VEHICLE_JOURNEY_STATUSES.contains(journeyStatus);

        boolean proximityOnVehicle = false;
        Optional<LatLng> studentCoords = parseLatLng(studentAssignment.getLastLocation());
        if (studentCoords.isPresent()) {
            double distance = geoMath.calculateDistanceMeters(
                    studentCoords.get().latitude().doubleValue(),
                    studentCoords.get().longitude().doubleValue(),
                    vehicleCoords.get().latitude().doubleValue(),
                    vehicleCoords.get().longitude().doubleValue());
            proximityOnVehicle = distance <= ON_VEHICLE_PROXIMITY_METERS;
        }

        boolean onVehicle = proximityOnVehicle || (journeyOnVehicle && !openSeparation);
        if (!onVehicle) {
            return ProxyDecision.device();
        }

        String vehicleSignal = "UNKNOWN";
        try {
            if (vehicleAssignment.getLastLocation() != null) {
                JsonNode node = objectMapper.readTree(vehicleAssignment.getLastLocation());
                if (node.hasNonNull("signalStatus")) {
                    vehicleSignal = node.get("signalStatus").asText("UNKNOWN");
                }
            }
        } catch (Exception ignored) {
            // keep UNKNOWN
        }

        return new ProxyDecision(true, vehicleId, vehicleCoords.get(), vehicleSignal);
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
            return Optional.of(new LatLng(
                    node.get("latitude").decimalValue(),
                    node.get("longitude").decimalValue()));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public record PlanContext(
            Map<UUID, UUID> studentToVehicle,
            Map<UUID, TrackerAssignment> vehicleAssignments,
            Map<UUID, String> journeyStatusByVehicle,
            Set<UUID> openSeparationAssignmentIds
    ) {}
}
