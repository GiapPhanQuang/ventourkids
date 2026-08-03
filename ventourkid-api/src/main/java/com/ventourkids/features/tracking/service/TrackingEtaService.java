package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.features.tracking.dto.RouteEtaDto;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackingAlert;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.event.TrackingAlertRaisedEvent;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingAlertRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import com.ventourkids.management.operationplan.repository.OperationCheckpointRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TrackingEtaService {

    private static final Duration REFRESH_INTERVAL = Duration.ofSeconds(60);
    private static final double REFRESH_DISTANCE_METERS = 250D;
    private static final int DEFAULT_ETA_DELAY_MINUTES = 10;

    private final RouteEtaService routeEtaService;
    private final OperationCheckpointRepository checkpointRepository;
    private final TrackerAssignmentRepository assignmentRepository;
    private final VehicleJourneyRepository journeyRepository;
    private final TrackingAlertRepository trackingAlertRepository;
    private final TrackingSseService trackingSseService;
    private final GeoMath geoMath;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional
    public void refreshEta(TrackerAssignment assignment, BigDecimal latitude, BigDecimal longitude, UUID deviceId) {
        if (assignment == null || assignment.getOperationPlanId() == null || latitude == null || longitude == null) {
            return;
        }
        OperationCheckpoint checkpoint = nextCheckpoint(assignment);
        if (checkpoint == null) {
            return;
        }
        if (!shouldRefresh(assignment, checkpoint, latitude, longitude)) {
            return;
        }

        RouteEtaDto route = routeEtaService.routeEta(
                latitude, longitude,
                BigDecimal.valueOf(checkpoint.getLatitude()),
                BigDecimal.valueOf(checkpoint.getLongitude()));

        Instant now = Instant.now();
        ObjectNode eta = objectMapper.createObjectNode();
        eta.put("assignmentId", assignment.getId().toString());
        eta.put("checkpointId", checkpoint.getId().toString());
        eta.put("originLatitude", latitude.doubleValue());
        eta.put("originLongitude", longitude.doubleValue());
        eta.put("calculatedAt", now.toString());

        ObjectNode previous = readEta(assignment);
        boolean sameCheckpoint = previous.path("checkpointId").asText("").equals(checkpoint.getId().toString());
        Instant lastSuccessfulAt = parseInstant(previous.path("lastSuccessfulAt").asText(null));

        if (route.degraded() || route.durationSeconds() == null || route.distanceMeters() == null) {
            boolean canUseStale = sameCheckpoint
                    && lastSuccessfulAt != null
                    && lastSuccessfulAt.isAfter(now.minus(Duration.ofMinutes(5)));
            eta.put("providerStatus", canUseStale ? "STALE" : "UNAVAILABLE");
            if (canUseStale) {
                copyIfPresent(previous, eta, "distanceMeters", "durationSeconds", "estimatedArrivalAt", "delayed", "lastSuccessfulAt");
            } else {
                eta.putNull("distanceMeters");
                eta.putNull("durationSeconds");
                eta.putNull("estimatedArrivalAt");
                eta.put("delayed", false);
            }
        } else {
            Instant estimatedArrival = now.plusSeconds(route.durationSeconds());
            eta.put("providerStatus", "READY");
            eta.put("lastSuccessfulAt", now.toString());
            eta.put("distanceMeters", route.distanceMeters());
            eta.put("durationSeconds", route.durationSeconds());
            eta.put("estimatedArrivalAt", estimatedArrival.toString());
            int delayMinutes = etaDelayMinutes(assignment.getOperationPlanId());
            boolean delayed = checkpoint.getPlannedStart() != null
                    && estimatedArrival.isAfter(checkpoint.getPlannedStart().plus(Duration.ofMinutes(delayMinutes)));
            eta.put("delayed", delayed);
            if (delayed) {
                openEtaDelayAlert(assignment, deviceId, checkpoint, estimatedArrival, now);
            } else {
                resolveEtaDelayAlert(assignment, deviceId);
            }
        }

        try {
            ObjectNode byCheckpoint = objectMapper.createObjectNode();
            byCheckpoint.set(checkpoint.getId().toString(), eta);
            byCheckpoint.set("_next", eta);
            assignment.setEtaByCheckpoint(objectMapper.writeValueAsString(byCheckpoint));
            assignmentRepository.save(assignment);
            trackingSseService.publishEvent(assignment.getOperationPlanId(), "eta.updated", eta);
        } catch (Exception exception) {
            log.warn("Failed to persist ETA for assignment {}: {}", assignment.getId(), exception.getMessage());
        }
    }

    private boolean shouldRefresh(
            TrackerAssignment assignment,
            OperationCheckpoint checkpoint,
            BigDecimal latitude,
            BigDecimal longitude) {
        ObjectNode previous = readEta(assignment);
        String previousCheckpointId = previous.path("checkpointId").asText("");
        if (!checkpoint.getId().toString().equals(previousCheckpointId)) {
            return true;
        }
        Instant calculatedAt = parseInstant(previous.path("calculatedAt").asText(null));
        if (calculatedAt == null || calculatedAt.isBefore(Instant.now().minus(REFRESH_INTERVAL))) {
            return true;
        }
        if (!previous.has("originLatitude") || !previous.has("originLongitude")) {
            return true;
        }
        return geoMath.calculateDistanceMeters(
                previous.path("originLatitude").asDouble(),
                previous.path("originLongitude").asDouble(),
                latitude.doubleValue(),
                longitude.doubleValue()) >= REFRESH_DISTANCE_METERS;
    }

    private OperationCheckpoint nextCheckpoint(TrackerAssignment assignment) {
        if (assignment.getOperationVehicleId() != null) {
            List<VehicleJourney> journeys = journeyRepository.findByOperationVehicleId(assignment.getOperationVehicleId());
            boolean arrived = journeys.stream().anyMatch(journey ->
                    assignment.getOperationPlanId().equals(journey.getOperationPlanId())
                            && ("ARRIVED".equalsIgnoreCase(journey.getStatus())
                            || "COMPLETED".equalsIgnoreCase(journey.getStatus())));
            if (arrived) {
                return null;
            }
        }

        ObjectNode geofenceStates = readGeofence(assignment);
        List<OperationCheckpoint> checkpoints = checkpointRepository
                .findByOperationPlanIdOrderBySortOrderAsc(assignment.getOperationPlanId());
        for (OperationCheckpoint checkpoint : checkpoints) {
            if (checkpoint.getLatitude() == null || checkpoint.getLongitude() == null) {
                continue;
            }
            String key = "CHECKPOINT:" + checkpoint.getId();
            if (geofenceStates.path(key).path("inside").asBoolean(false)) {
                continue;
            }
            return checkpoint;
        }
        return null;
    }

    private int etaDelayMinutes(UUID operationPlanId) {
        try {
            Object result = entityManager.createNativeQuery(
                            "SELECT tracking_policy::text FROM operation_plans WHERE id = :planId")
                    .setParameter("planId", operationPlanId)
                    .getSingleResult();
            if (result == null) {
                return DEFAULT_ETA_DELAY_MINUTES;
            }
            JsonNode policy = objectMapper.readTree(result.toString());
            if (policy.has("etaDelayMinutes")) {
                return policy.get("etaDelayMinutes").asInt(DEFAULT_ETA_DELAY_MINUTES);
            }
            if (policy.has("eta_delay_minutes")) {
                return policy.get("eta_delay_minutes").asInt(DEFAULT_ETA_DELAY_MINUTES);
            }
        } catch (Exception ignored) {
            // default
        }
        return DEFAULT_ETA_DELAY_MINUTES;
    }

    private void openEtaDelayAlert(
            TrackerAssignment assignment,
            UUID deviceId,
            OperationCheckpoint checkpoint,
            Instant estimatedArrival,
            Instant now) {
        String dedupeKey = "ETA_DELAY:" + assignment.getId();
        trackingAlertRepository.findByOperationPlanIdAndDedupeKeyAndStatus(
                        assignment.getOperationPlanId(), dedupeKey, "OPEN")
                .ifPresentOrElse(existing -> {
                    existing.setLastOccurredAt(now);
                    existing.setMessage("ETA hiện tại trễ hơn thời gian kế hoạch checkpoint " + checkpoint.getName());
                    trackingAlertRepository.save(existing);
                    trackingSseService.publishEvent(assignment.getOperationPlanId(), "alert.updated", existing);
                }, () -> {
                    var alert = com.ventourkids.features.tracking.entity.TrackingAlert.builder()
                            .operationPlanId(assignment.getOperationPlanId())
                            .assignmentId(assignment.getId())
                            .deviceId(deviceId)
                            .alertType("ETA_DELAY")
                            .severity("WARNING")
                            .status("OPEN")
                            .dedupeKey(dedupeKey)
                            .title("Dự kiến đến trễ")
                            .message("ETA hiện tại trễ hơn thời gian kế hoạch checkpoint " + checkpoint.getName())
                            .evidence("{\"checkpointId\":\"" + checkpoint.getId()
                                    + "\",\"estimatedArrivalAt\":\"" + estimatedArrival + "\"}")
                            .firstOccurredAt(now)
                            .lastOccurredAt(now)
                            .build();
                    trackingAlertRepository.save(alert);
                    trackingSseService.publishEvent(assignment.getOperationPlanId(), "alert.updated", alert);
                    publishRaised(alert);
                });
    }

    private void resolveEtaDelayAlert(TrackerAssignment assignment, UUID deviceId) {
        String dedupeKey = "ETA_DELAY:" + assignment.getId();
        trackingAlertRepository.findByOperationPlanIdAndDedupeKeyAndStatus(
                        assignment.getOperationPlanId(), dedupeKey, "OPEN")
                .ifPresent(existing -> {
                    existing.setStatus("RESOLVED");
                    existing.setResolvedAt(Instant.now());
                    existing.setResolutionNote("ETA returned within the planned threshold");
                    trackingAlertRepository.save(existing);
                    trackingSseService.publishEvent(assignment.getOperationPlanId(), "alert.updated", existing);
                });
    }

    private ObjectNode readEta(TrackerAssignment assignment) {
        try {
            if (assignment.getEtaByCheckpoint() == null || assignment.getEtaByCheckpoint().isBlank()) {
                return objectMapper.createObjectNode();
            }
            JsonNode root = objectMapper.readTree(assignment.getEtaByCheckpoint());
            if (root.has("_next") && root.get("_next").isObject()) {
                return (ObjectNode) root.get("_next");
            }
            if (root.isObject() && root.has("checkpointId")) {
                return (ObjectNode) root;
            }
            return objectMapper.createObjectNode();
        } catch (Exception exception) {
            return objectMapper.createObjectNode();
        }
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

    private ObjectNode readGeofence(TrackerAssignment assignment) {
        try {
            if (assignment.getGeofenceStates() == null || assignment.getGeofenceStates().isBlank()) {
                return objectMapper.createObjectNode();
            }
            JsonNode root = objectMapper.readTree(assignment.getGeofenceStates());
            return root.isObject() ? (ObjectNode) root : objectMapper.createObjectNode();
        } catch (Exception exception) {
            return objectMapper.createObjectNode();
        }
    }

    private Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (Exception exception) {
            return null;
        }
    }

    private void copyIfPresent(ObjectNode from, ObjectNode to, String... fields) {
        for (String field : fields) {
            if (from.has(field) && !from.get(field).isNull()) {
                to.set(field, from.get(field));
            }
        }
    }
}
