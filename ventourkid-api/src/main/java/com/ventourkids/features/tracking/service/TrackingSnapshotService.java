package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.dto.TrackingContractDto.*;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.repository.GpsDeviceRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.management.activity.entity.Activity;
import com.ventourkids.management.activity.repository.ActivityRepository;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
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
        List<CheckpointView> checkpoints = planCheckpoints.stream()
                .map(checkpoint -> toCheckpoint(checkpoint, activitiesById.get(checkpoint.getActivityId())))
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
        return trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(operationPlanId).stream()
                .map(this::toLocation)
                .toList();
    }

    public TrackerLocationView locationForAssignment(UUID assignmentId) {
        TrackerAssignment assignment = trackerAssignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assignment not found"));
        return toLocation(assignment);
    }

    private TrackerLocationView toLocation(TrackerAssignment assignment) {
        GpsDevice device = gpsDeviceRepository.findById(assignment.getDeviceId()).orElse(null);
        BigDecimal lat = null;
        BigDecimal lng = null;
        BigDecimal speed = null;
        Integer battery = null;
        Instant recordedAt = null;
        if (assignment.getLastLocation() != null) {
            try {
                JsonNode node = objectMapper.readTree(assignment.getLastLocation());
                if (node.hasNonNull("latitude")) lat = node.get("latitude").decimalValue();
                if (node.hasNonNull("longitude")) lng = node.get("longitude").decimalValue();
                if (node.hasNonNull("speedKph")) speed = node.get("speedKph").decimalValue();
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
        var vehicle = assignment.getOperationVehicleId() == null ? null
                : operationVehicleRepository.findById(assignment.getOperationVehicleId()).orElse(null);
        return TrackerLocationView.builder()
                .assignmentId(assignment.getId())
                .targetType(assignment.getTargetType())
                .targetId(targetId)
                .deviceId(assignment.getDeviceId())
                .deviceCode(device != null ? device.getDeviceCode() : null)
                .vehicleLabel(vehicle == null ? null : (vehicle.getPlateNumber() != null && !vehicle.getPlateNumber().isBlank()
                        ? vehicle.getPlateNumber() : vehicle.getExternalLabel() != null ? vehicle.getExternalLabel() : vehicle.getVehicleType()))
                .driverName(vehicle == null ? null : vehicle.getDriverName())
                .driverPhone(vehicle == null ? null : vehicle.getDriverPhone())
                .latitude(lat)
                .longitude(lng)
                .speedKph(speed)
                .signalStatus(device != null ? device.getSignalStatus() : "UNKNOWN")
                .deviceStatus(device != null ? device.getDeviceStatus() : null)
                .batteryLevel(battery != null ? battery : (device != null ? device.getBatteryLevel() : null))
                .signalQuality(device != null ? device.getSignalQuality() : null)
                .recordedAt(recordedAt)
                .lastSeenAgeSeconds(age)
                .build();
    }

    /**
     * Older plans were seeded before checkpoint coordinates were persisted.  Keep
     * the plan's explicitly saved coordinate authoritative, but expose the
     * activity destination as a read-only fallback so those planned stops still
     * appear on the tracking map.
     */
    private CheckpointView toCheckpoint(OperationCheckpoint checkpoint, Activity activity) {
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
                .build();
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
