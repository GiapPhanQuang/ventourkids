package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse.CheckpointStopStatus;
import com.ventourkids.features.tracking.dto.TrackingContractDto.*;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrackingSnapshotService {

    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final GpsDeviceRepository gpsDeviceRepository;
    private final ActivityRepository activityRepository;
    private final OperationCheckpointRepository operationCheckpointRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final TrackingAlertRepository trackingAlertRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;
    private final StudentVehicleLocationProxyService studentVehicleLocationProxyService;
    private final CheckpointProgressService checkpointProgressService;
    private final ObjectMapper objectMapper;

    public TrackingSnapshotResponse snapshot(UUID operationPlanId) {
        List<TrackerLocationView> locations = locationsForPlan(operationPlanId);
        List<OperationCheckpoint> planCheckpoints = operationCheckpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(operationPlanId);
        Map<UUID, Activity> activitiesById = new HashMap<>();
        activityRepository.findAllById(planCheckpoints.stream()
                        .map(OperationCheckpoint::getActivityId)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList())
                .forEach(activity -> activitiesById.put(activity.getId(), activity));

        Map<UUID, CheckpointStopStatus> progressByCheckpointId = loadCheckpointProgress(operationPlanId);
        List<CheckpointView> checkpoints = planCheckpoints.stream()
                .map(checkpoint -> toCheckpoint(
                        checkpoint,
                        activitiesById.get(checkpoint.getActivityId()),
                        progressByCheckpointId.get(checkpoint.getId())))
                .toList();
        List<AlertView> alerts = trackingAlertRepository
                .findByOperationPlanIdAndStatus(operationPlanId, "OPEN")
                .stream()
                .map(this::toAlert)
                .toList();

        List<Map<String, Object>> etas = new ArrayList<>();
        for (TrackerAssignment assignment : trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId)) {
            if (assignment.getEtaByCheckpoint() == null || assignment.getEtaByCheckpoint().isBlank()
                    || "{}".equals(assignment.getEtaByCheckpoint())) {
                continue;
            }
            try {
                var root = objectMapper.readTree(assignment.getEtaByCheckpoint());
                var next = root.has("_next") ? root.get("_next") : root;
                if (next != null && next.isObject()) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> parsed = objectMapper.convertValue(next, Map.class);
                    parsed.putIfAbsent("assignmentId", assignment.getId().toString());
                    etas.add(parsed);
                }
            } catch (Exception ignored) {
                // skip malformed eta json
            }
        }

        return TrackingSnapshotResponse.builder()
                .operationPlanId(operationPlanId)
                .generatedAt(Instant.now())
                .locations(locations)
                .etas(etas)
                .checkpoints(checkpoints)
                .activeAlerts(alerts)
                .build();
    }

    public List<TrackerLocationView> locationsForPlan(UUID operationPlanId) {
        List<TrackerAssignment> assignments =
                trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId);
        StudentVehicleLocationProxyService.PlanContext proxyContext =
                studentVehicleLocationProxyService.loadPlanContext(operationPlanId);
        Map<UUID, String> studentNames = loadStudentNames(assignments);
        Map<UUID, OperationVehicle> vehiclesById = loadVehicles(assignments, proxyContext);
        return assignments.stream()
                .map(assignment -> toLocation(assignment, proxyContext, studentNames, vehiclesById))
                .toList();
    }

    public TrackerLocationView locationForAssignment(UUID assignmentId) {
        TrackerAssignment assignment = trackerAssignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found"));
        StudentVehicleLocationProxyService.PlanContext proxyContext =
                assignment.getOperationPlanId() == null
                        ? new StudentVehicleLocationProxyService.PlanContext(
                                Map.of(), Map.of(), Map.of(), java.util.Set.of())
                        : studentVehicleLocationProxyService.loadPlanContext(assignment.getOperationPlanId());
        Map<UUID, String> studentNames = loadStudentNames(List.of(assignment));
        Map<UUID, OperationVehicle> vehiclesById = loadVehicles(List.of(assignment), proxyContext);
        return toLocation(assignment, proxyContext, studentNames, vehiclesById);
    }

    private TrackerLocationView toLocation(
            TrackerAssignment assignment,
            StudentVehicleLocationProxyService.PlanContext proxyContext,
            Map<UUID, String> studentNames,
            Map<UUID, OperationVehicle> vehiclesById) {
        GpsDevice device = gpsDeviceRepository.findById(assignment.getDeviceId()).orElse(null);
        BigDecimal lat = null;
        BigDecimal lng = null;
        Integer battery = null;
        Instant recordedAt = null;
        if (assignment.getLastLocation() != null) {
            try {
                JsonNode node = objectMapper.readTree(assignment.getLastLocation());
                if (node.hasNonNull("latitude")) lat = node.get("latitude").decimalValue();
                if (node.hasNonNull("longitude")) lng = node.get("longitude").decimalValue();
                if (node.hasNonNull("batteryLevel")) battery = node.get("batteryLevel").asInt();
                if (node.hasNonNull("recordedAt")) recordedAt = Instant.parse(node.get("recordedAt").asText());
            } catch (Exception ignored) {
                // leave nulls
            }
        }
        Instant seenAt = device != null ? device.getLastSeenAt() : null;
        Long age = seenAt == null ? null : Duration.between(seenAt, Instant.now()).getSeconds();
        UUID targetId = assignment.getOperationVehicleId() != null
                ? assignment.getOperationVehicleId()
                : assignment.getRosterStudentId() != null
                ? assignment.getRosterStudentId()
                : assignment.getTargetId();

        String locationSource = StudentVehicleLocationProxyService.LOCATION_SOURCE_DEVICE;
        UUID coLocatedVehicleId = null;
        String signalStatus = device != null ? device.getSignalStatus() : "UNKNOWN";
        String vehicleLabel = null;
        String driverName = null;
        String driverPhone = null;

        OperationVehicle ownVehicle = assignment.getOperationVehicleId() == null
                ? null
                : vehiclesById.get(assignment.getOperationVehicleId());
        if (ownVehicle != null) {
            vehicleLabel = vehicleDisplayLabel(ownVehicle);
            driverName = ownVehicle.getDriverName();
            driverPhone = ownVehicle.getDriverPhone();
        }

        StudentVehicleLocationProxyService.ProxyDecision proxy =
                studentVehicleLocationProxyService.resolveWithContext(assignment, proxyContext);
        if (proxy.proxy() && proxy.vehicleCoordinates() != null) {
            locationSource = StudentVehicleLocationProxyService.LOCATION_SOURCE_VEHICLE_PROXY;
            coLocatedVehicleId = proxy.coLocatedVehicleId();
            lat = proxy.vehicleCoordinates().latitude();
            lng = proxy.vehicleCoordinates().longitude();
            if (proxy.vehicleSignalStatus() != null) {
                signalStatus = proxy.vehicleSignalStatus();
            }
            OperationVehicle colocated = vehiclesById.get(proxy.coLocatedVehicleId());
            if (colocated != null) {
                vehicleLabel = vehicleDisplayLabel(colocated);
                driverName = colocated.getDriverName();
                driverPhone = colocated.getDriverPhone();
            }
        }

        String studentName = assignment.getRosterStudentId() == null
                ? null
                : studentNames.get(assignment.getRosterStudentId());

        return TrackerLocationView.builder()
                .assignmentId(assignment.getId())
                .targetType(assignment.getTargetType())
                .targetId(targetId)
                .deviceId(assignment.getDeviceId())
                .deviceCode(device != null ? device.getDeviceCode() : null)
                .vehicleLabel(vehicleLabel)
                .driverName(driverName)
                .driverPhone(driverPhone)
                .studentName(studentName)
                .locationSource(locationSource)
                .coLocatedVehicleId(coLocatedVehicleId)
                .latitude(lat)
                .longitude(lng)
                .signalStatus(signalStatus)
                .deviceStatus(device != null ? device.getDeviceStatus() : null)
                .batteryLevel(battery != null ? battery : (device != null ? device.getBatteryLevel() : null))
                .signalQuality(device != null ? device.getSignalQuality() : null)
                .recordedAt(recordedAt)
                .lastSeenAgeSeconds(age)
                .build();
    }

    private Map<UUID, String> loadStudentNames(List<TrackerAssignment> assignments) {
        List<UUID> studentIds = assignments.stream()
                .map(TrackerAssignment::getRosterStudentId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (studentIds.isEmpty()) {
            return Map.of();
        }
        return bookingRosterStudentRepository.findAllById(studentIds).stream()
                .filter(student -> student.getFullNameMasked() != null)
                .collect(Collectors.toMap(BookingRosterStudent::getId, BookingRosterStudent::getFullNameMasked, (a, b) -> a));
    }

    private Map<UUID, OperationVehicle> loadVehicles(
            List<TrackerAssignment> assignments,
            StudentVehicleLocationProxyService.PlanContext proxyContext) {
        java.util.Set<UUID> vehicleIds = new java.util.HashSet<>();
        for (TrackerAssignment assignment : assignments) {
            if (assignment.getOperationVehicleId() != null) {
                vehicleIds.add(assignment.getOperationVehicleId());
            }
        }
        vehicleIds.addAll(proxyContext.vehicleAssignments().keySet());
        if (vehicleIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, OperationVehicle> map = new HashMap<>();
        operationVehicleRepository.findAllById(vehicleIds)
                .forEach(vehicle -> map.put(vehicle.getId(), vehicle));
        return map;
    }

    private static String vehicleDisplayLabel(OperationVehicle vehicle) {
        if (vehicle.getPlateNumber() != null && !vehicle.getPlateNumber().isBlank()) {
            return vehicle.getPlateNumber();
        }
        if (vehicle.getExternalLabel() != null && !vehicle.getExternalLabel().isBlank()) {
            return vehicle.getExternalLabel();
        }
        return vehicle.getVehicleType();
    }

    /**
     * Older plans were seeded before checkpoint coordinates were persisted.  Keep
     * the plan's explicitly saved coordinate authoritative, but expose the
     * activity destination as a read-only fallback so those planned stops still
     * appear on the tracking map.
     */
    private CheckpointView toCheckpoint(
            OperationCheckpoint checkpoint,
            Activity activity,
            CheckpointStopStatus progress) {
        Double latitude = checkpoint.getLatitude();
        Double longitude = checkpoint.getLongitude();
        if ((latitude == null || longitude == null)
                && activity != null && activity.getDestination() != null) {
            latitude = activity.getDestination().getLatitude();
            longitude = activity.getDestination().getLongitude();
        }
        return CheckpointView.builder()
                .id(checkpoint.getId())
                .sortOrder(checkpoint.getSortOrder())
                .kind(checkpoint.getKind())
                .name(checkpoint.getName())
                .latitude(latitude)
                .longitude(longitude)
                .plannedStart(checkpoint.getPlannedStart())
                .progressStatus(progress == null ? null : progress.status())
                .arrivedAt(progress == null ? null : progress.arrivedAt())
                .completedAt(progress == null ? null : progress.completedAt())
                .build();
    }

    private Map<UUID, CheckpointStopStatus> loadCheckpointProgress(UUID operationPlanId) {
        UUID primaryVehicleId = trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId)
                .stream()
                .filter(assignment -> "VEHICLE".equalsIgnoreCase(assignment.getTargetType()))
                .map(TrackerAssignment::getOperationVehicleId)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        if (primaryVehicleId == null) {
            return Map.of();
        }
        try {
            CheckpointProgressResponse progress = checkpointProgressService.getProgress(
                    operationPlanId, primaryVehicleId);
            Map<UUID, CheckpointStopStatus> byId = new HashMap<>();
            for (CheckpointStopStatus stop : progress.checkpoints()) {
                byId.put(stop.id(), stop);
            }
            return byId;
        } catch (RuntimeException ignored) {
            return Map.of();
        }
    }

    private AlertView toAlert(TrackingAlert alert) {
        return AlertView.builder()
                .id(alert.getId())
                .operationPlanId(alert.getOperationPlanId())
                .assignmentId(alert.getAssignmentId())
                .alertType(alert.getAlertType())
                .severity(alert.getSeverity())
                .status(alert.getStatus())
                .title(alert.getTitle())
                .message(alert.getMessage())
                .firstOccurredAt(alert.getFirstOccurredAt())
                .lastOccurredAt(alert.getLastOccurredAt())
                .build();
    }
}
