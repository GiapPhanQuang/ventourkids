package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.features.tracking.entity.*;
import com.ventourkids.features.tracking.event.TrackingAlertRaisedEvent;
import com.ventourkids.features.tracking.repository.*;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TelemetrySyncProcessor {

    private static final double GEOFENCE_RADIUS_METERS = 150.0;

    private final TrackerAssignmentRepository trackerAssignmentRepository;
    private final OperationCheckpointRepository operationCheckpointRepository;
    private final OperationVehicleRepository operationVehicleRepository;
    private final TrackingAlertRepository trackingAlertRepository;
    private final TrackingSseService trackingSseService;
    private final GpsDeviceRepository gpsDeviceRepository;
    private final TrackingEtaService trackingEtaService;
    private final StudentVehicleLocationProxyService studentVehicleLocationProxyService;
    private final GeoMath geoMath;
    private final ObjectMapper objectMapper;
    private final GeofenceCheckpointService geofenceCheckpointService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void processTelemetry(TelemetryEvent event, GpsDevice device) {
        trackerAssignmentRepository.findByDeviceIdAndActiveTrue(device.getId()).ifPresent(assignment -> {
            try {
                StudentVehicleLocationProxyService.ProxyDecision proxy =
                        studentVehicleLocationProxyService.resolve(assignment);
                boolean useVehicleLocation = proxy.proxy() && proxy.vehicleCoordinates() != null;
                String trackedUnit = trackedUnitLabel(assignment, device);
                ObjectNode lastLoc = objectMapper.createObjectNode();
                lastLoc.put("assignmentId", assignment.getId().toString());
                lastLoc.put("targetType", assignment.getTargetType());
                if (assignment.getOperationVehicleId() != null) {
                    lastLoc.put("targetId", assignment.getOperationVehicleId().toString());
                    lastLoc.put("operationVehicleId", assignment.getOperationVehicleId().toString());
                } else if (assignment.getRosterStudentId() != null) {
                    lastLoc.put("targetId", assignment.getRosterStudentId().toString());
                    lastLoc.put("rosterStudentId", assignment.getRosterStudentId().toString());
                }
                lastLoc.put("deviceId", device.getId().toString());
                lastLoc.put("deviceCode", device.getDeviceCode());
                lastLoc.put("latitude", useVehicleLocation
                        ? proxy.vehicleCoordinates().latitude().doubleValue()
                        : event.getLatitude() != null ? event.getLatitude().doubleValue() : 0.0);
                lastLoc.put("longitude", useVehicleLocation
                        ? proxy.vehicleCoordinates().longitude().doubleValue()
                        : event.getLongitude() != null ? event.getLongitude().doubleValue() : 0.0);

                lastLoc.put("headingDegrees", event.getHeadingDegrees() != null ? event.getHeadingDegrees().doubleValue() : 0.0);
                lastLoc.put("batteryLevel", event.getBatteryLevel() != null ? event.getBatteryLevel() : 100);
                lastLoc.put("signalStatus", useVehicleLocation
                        ? proxy.vehicleSignalStatus()
                        : device.getSignalStatus());
                lastLoc.put("recordedAt", event.getRecordedAt() != null ? event.getRecordedAt().toString() : Instant.now().toString());
                lastLoc.put("locationSource", useVehicleLocation
                        ? StudentVehicleLocationProxyService.LOCATION_SOURCE_VEHICLE_PROXY
                        : StudentVehicleLocationProxyService.LOCATION_SOURCE_DEVICE);
                if (useVehicleLocation && proxy.coLocatedVehicleId() != null) {
                    lastLoc.put("coLocatedVehicleId", proxy.coLocatedVehicleId().toString());
                }

                // A boarded student is operationally located by the assigned vehicle.
                assignment.setLastLocation(objectMapper.writeValueAsString(lastLoc));

                if (!useVehicleLocation && assignment.getOperationPlanId() != null
                        && event.getLatitude() != null && event.getLongitude() != null) {
                    processGeofence(assignment, device, event, trackedUnit);
                    if ("POSITION".equalsIgnoreCase(event.getEventType())
                            || "SOS".equalsIgnoreCase(event.getEventType())) {
                        trackingEtaService.refreshEta(
                                assignment, event.getLatitude(), event.getLongitude(), device.getId());
                    }
                }

                if ("SOS".equalsIgnoreCase(event.getEventType())) {
                    TrackingAlert alert = createOrUpdateAlert(assignment.getOperationPlanId(), assignment.getId(), device.getId(),
                            "SOS", "CRITICAL", "Tín hiệu SOS từ " + trackedUnit,
                            "Hệ thống nhận tín hiệu SOS khẩn cấp từ " + trackedUnit + ".");
                    if (alert != null) {
                        trackingSseService.publishEvent(assignment.getOperationPlanId(), "alert.updated", alert);
                    }
                }

                if (event.getBatteryLevel() != null && event.getBatteryLevel() < 15) {
                    TrackingAlert alert = createOrUpdateAlert(assignment.getOperationPlanId(), assignment.getId(), device.getId(),
                            "LOW_BATTERY", "WARNING", "Pin " + trackedUnit + " sắp cạn",
                            "Mức pin của " + trackedUnit + " còn " + event.getBatteryLevel() + "%.");
                    if (alert != null) {
                        trackingSseService.publishEvent(assignment.getOperationPlanId(), "alert.updated", alert);
                    }
                }

                trackerAssignmentRepository.save(assignment);
                gpsDeviceRepository.save(device);

                ObjectNode ssePayload = lastLoc.deepCopy();
                if (useVehicleLocation) {
                    ssePayload.put("latitude", proxy.vehicleCoordinates().latitude().doubleValue());
                    ssePayload.put("longitude", proxy.vehicleCoordinates().longitude().doubleValue());
                    ssePayload.put("locationSource", StudentVehicleLocationProxyService.LOCATION_SOURCE_VEHICLE_PROXY);
                    if (proxy.coLocatedVehicleId() != null) {
                        ssePayload.put("coLocatedVehicleId", proxy.coLocatedVehicleId().toString());
                    }
                    if (proxy.vehicleSignalStatus() != null) {
                        ssePayload.put("signalStatus", proxy.vehicleSignalStatus());
                    }
                }

                trackingSseService.publishEvent(assignment.getOperationPlanId(), "location.updated", ssePayload);
                publishProxiedStudentLocations(assignment);
            } catch (Exception e) {
                log.error("Error processing telemetry for device {}", device.getDeviceCode(), e);
            }
        });
    }

    /**
     * When a vehicle tracker moves, fan out proxy location updates for students currently
     * co-located on that bus so the map stays in sync without waiting for student telemetry.
     */
    private void publishProxiedStudentLocations(TrackerAssignment vehicleAssignment) {
        if (!"VEHICLE".equalsIgnoreCase(vehicleAssignment.getTargetType())
                || vehicleAssignment.getOperationVehicleId() == null
                || vehicleAssignment.getOperationPlanId() == null) {
            return;
        }
        StudentVehicleLocationProxyService.PlanContext context =
                studentVehicleLocationProxyService.loadPlanContext(vehicleAssignment.getOperationPlanId());
        for (TrackerAssignment studentAssignment :
                trackerAssignmentRepository.findByOperationPlanIdAndActiveTrue(vehicleAssignment.getOperationPlanId())) {
            if (!"SELECTED_STUDENT".equalsIgnoreCase(studentAssignment.getTargetType())) {
                continue;
            }
            StudentVehicleLocationProxyService.ProxyDecision proxy =
                    studentVehicleLocationProxyService.resolveWithContext(studentAssignment, context);
            if (!proxy.proxy()
                    || proxy.vehicleCoordinates() == null
                    || !vehicleAssignment.getOperationVehicleId().equals(proxy.coLocatedVehicleId())) {
                continue;
            }
            try {
                ObjectNode payload = objectMapper.createObjectNode();
                payload.put("assignmentId", studentAssignment.getId().toString());
                payload.put("targetType", studentAssignment.getTargetType());
                if (studentAssignment.getRosterStudentId() != null) {
                    payload.put("targetId", studentAssignment.getRosterStudentId().toString());
                    payload.put("rosterStudentId", studentAssignment.getRosterStudentId().toString());
                }
                payload.put("deviceId", studentAssignment.getDeviceId().toString());
                payload.put("latitude", proxy.vehicleCoordinates().latitude().doubleValue());
                payload.put("longitude", proxy.vehicleCoordinates().longitude().doubleValue());
                payload.put("locationSource", StudentVehicleLocationProxyService.LOCATION_SOURCE_VEHICLE_PROXY);
                payload.put("coLocatedVehicleId", proxy.coLocatedVehicleId().toString());
                if (proxy.vehicleSignalStatus() != null) {
                    payload.put("signalStatus", proxy.vehicleSignalStatus());
                }
                if (studentAssignment.getLastLocation() != null) {
                    JsonNode existing = objectMapper.readTree(studentAssignment.getLastLocation());
                    if (existing.hasNonNull("recordedAt")) {
                        payload.put("recordedAt", existing.get("recordedAt").asText());
                    }
                    if (existing.hasNonNull("batteryLevel")) {
                        payload.put("batteryLevel", existing.get("batteryLevel").asInt());
                    }
                }
                trackingSseService.publishEvent(
                        vehicleAssignment.getOperationPlanId(), "location.updated", payload);
            } catch (Exception ex) {
                log.warn("Failed to publish proxied student location for {}", studentAssignment.getId(), ex);
            }
        }
    }

    private void processGeofence(
            TrackerAssignment assignment, GpsDevice device, TelemetryEvent event, String trackedUnit) throws Exception {
        List<OperationCheckpoint> checkpoints = operationCheckpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(assignment.getOperationPlanId());

        ObjectNode previous = objectMapper.createObjectNode();
        if (assignment.getGeofenceStates() != null && !assignment.getGeofenceStates().isBlank()) {
            previous = (ObjectNode) objectMapper.readTree(assignment.getGeofenceStates());
        }

        ObjectNode geofenceStates = objectMapper.createObjectNode();
        for (OperationCheckpoint cp : checkpoints) {
            if (cp.getLatitude() == null || cp.getLongitude() == null) {
                continue;
            }
            String key = "CHECKPOINT:" + cp.getId();
            double dist = geoMath.calculateDistanceMeters(
                    event.getLatitude().doubleValue(), event.getLongitude().doubleValue(),
                    cp.getLatitude(), cp.getLongitude());
            boolean inside = dist <= GEOFENCE_RADIUS_METERS;
            boolean wasInside = previous.path(key).path("inside").asBoolean(false);

            ObjectNode cpState = objectMapper.createObjectNode();
            cpState.put("checkpointId", cp.getId().toString());
            cpState.put("fenceType", "CHECKPOINT");
            cpState.put("fenceReferenceId", cp.getId().toString());
            cpState.put("inside", inside);
            cpState.put("distanceMeters", dist);

            if (inside && !wasInside) {
                // A departure checkpoint can share the school's coordinate with the
                // pickup checkpoint. Only announce it after the operational current
                // checkpoint accepted the geofence arrival.
                boolean arrivalRecorded = geofenceCheckpointService
                        .recordArrivalIfEligible(assignment, device, event, cp);
                cpState.put("arrivalRecorded", arrivalRecorded);
                if (arrivalRecorded) {
                    TrackingAlert alert = createOrUpdateAlert(assignment.getOperationPlanId(), assignment.getId(), device.getId(),
                            "GEOFENCE_ENTER", "INFO", trackedUnit + " đã đến " + cp.getName(),
                            "GPS ghi nhận " + trackedUnit.toLowerCase() + " đã vào phạm vi " + cp.getName() + ".",
                            cp.getId().toString());
                    if (alert != null) {
                        trackingSseService.publishEvent(assignment.getOperationPlanId(), "alert.updated", alert);
                    }
                }
            } else if (!inside && wasInside) {
                boolean arrivalRecorded = previous.path(key).path("arrivalRecorded").asBoolean(false);
                cpState.put("arrivalRecorded", arrivalRecorded);
                if (arrivalRecorded) {
                    TrackingAlert alert = createOrUpdateAlert(assignment.getOperationPlanId(), assignment.getId(), device.getId(),
                            "GEOFENCE_EXIT", "WARNING", trackedUnit + " đã rời " + cp.getName(),
                            "GPS ghi nhận " + trackedUnit.toLowerCase() + " đã rời phạm vi " + cp.getName() + ".",
                            cp.getId().toString());
                    if (alert != null) {
                        trackingSseService.publishEvent(assignment.getOperationPlanId(), "alert.updated", alert);
                    }
                }
            }
            geofenceStates.set(key, cpState);
        }
        assignment.setGeofenceStates(objectMapper.writeValueAsString(geofenceStates));
    }

    private String trackedUnitLabel(TrackerAssignment assignment, GpsDevice device) {
        if (assignment.getOperationVehicleId() != null) {
            return operationVehicleRepository.findById(assignment.getOperationVehicleId())
                    .map(this::vehicleLabel)
                    .map(label -> "Xe " + label)
                    .orElse("Xe dùng thiết bị " + device.getDeviceCode());
        }
        return "Thiết bị " + device.getDeviceCode();
    }

    private String vehicleLabel(OperationVehicle vehicle) {
        if (vehicle.getPlateNumber() != null && !vehicle.getPlateNumber().isBlank()) {
            return vehicle.getPlateNumber().trim();
        }
        if (vehicle.getExternalLabel() != null && !vehicle.getExternalLabel().isBlank()) {
            return vehicle.getExternalLabel().trim();
        }
        return vehicle.getVehicleType();
    }

    private TrackingAlert createOrUpdateAlert(
            UUID planId, UUID assignmentId, UUID deviceId, String type, String severity, String title, String msg) {
        return createOrUpdateAlert(planId, assignmentId, deviceId, type, severity, title, msg, null);
    }

    private TrackingAlert createOrUpdateAlert(
            UUID planId, UUID assignmentId, UUID deviceId, String type, String severity,
            String title, String msg, String scope) {
        if (planId == null) {
            return null;
        }
        String dedupeKey = type + ":" + (assignmentId != null ? assignmentId : deviceId)
                + (scope == null || scope.isBlank() ? "" : ":" + scope);
        return trackingAlertRepository.findByOperationPlanIdAndDedupeKeyAndStatus(planId, dedupeKey, "OPEN")
                .map(existing -> {
                    existing.setLastOccurredAt(Instant.now());
                    existing.setSeverity(severity);
                    existing.setTitle(title);
                    existing.setMessage(msg);
                    return trackingAlertRepository.save(existing);
                })
                .orElseGet(() -> {
                    TrackingAlert alert = trackingAlertRepository.save(TrackingAlert.builder()
                        .operationPlanId(planId)
                        .assignmentId(assignmentId)
                        .deviceId(deviceId)
                        .alertType(type)
                        .severity(severity)
                        .status("OPEN")
                        .dedupeKey(dedupeKey)
                        .title(title)
                        .message(msg)
                        .firstOccurredAt(Instant.now())
                        .lastOccurredAt(Instant.now())
                        .build());
                    publishRaised(alert);
                    return alert;
                });
    }

    private void publishRaised(TrackingAlert alert) {
        eventPublisher.publishEvent(new TrackingAlertRaisedEvent(
                alert.getId(),
                alert.getOperationPlanId(),
                alert.getAlertType(),
                alert.getSeverity(),
                alert.getTitle(),
                alert.getMessage(),
                Instant.now()));
    }
}
