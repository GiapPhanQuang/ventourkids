package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.features.tracking.config.GeofenceCheckpointProperties;
import com.ventourkids.features.tracking.dto.OpsDto.StartJourneyRequest;
import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.CheckpointGeoRow;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.CheckpointProgressRow;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * GPS enter/exit of the vehicle's current checkpoint.
 * ENTER writes {@code ARRIVAL/GEOFENCE}; EXIT only raises an alert (Guide still ticks DEPARTURE).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GeofenceCheckpointService {

    private final GeofenceCheckpointProperties properties;
    private final TrackingQueryJdbcRepository trackingQueryJdbcRepository;
    private final VehicleJourneyRepository vehicleJourneyRepository;
    private final VehicleJourneyService vehicleJourneyService;
    private final OperationCheckpointEventRepository checkpointEventRepository;
    private final TrackingAlertService trackingAlertService;
    private final TrackingSseService trackingSseService;
    private final SameDestinationArrivalInheritance sameDestinationArrivalInheritance;
    private final GeoMath geoMath;
    private final ObjectMapper objectMapper;

    @Transactional
    public void process(TelemetryEvent event) {
        if (!properties.isEnabled()
                || event == null
                || event.getOperationPlanId() == null
                || event.getOperationVehicleId() == null
                || event.getLatitude() == null
                || event.getLongitude() == null) {
            return;
        }

        List<CheckpointProgressRow> stops =
                trackingQueryJdbcRepository.findCheckpointsByPlan(event.getOperationPlanId());
        if (stops.isEmpty()) {
            return;
        }

        VehicleJourney journey = findActiveJourney(event.getOperationPlanId(), event.getOperationVehicleId())
                .orElse(null);
        UUID currentId = currentCheckpointId(stops, journey);
        if (currentId == null) {
            return;
        }

        CheckpointGeoRow geo = trackingQueryJdbcRepository
                .findCheckpointGeo(event.getOperationPlanId(), currentId)
                .orElse(null);
        if (geo == null || geo.latitude() == null || geo.longitude() == null) {
            return;
        }

        double distance = geoMath.calculateDistanceMeters(
                event.getLatitude().doubleValue(),
                event.getLongitude().doubleValue(),
                geo.latitude(),
                geo.longitude());
        double enterRadius = Math.max(1.0, properties.getRadiusMeters());
        double exitRadius = Math.max(enterRadius, properties.getExitRadiusMeters());
        boolean inside = distance <= enterRadius;
        boolean outside = distance > exitRadius;

        boolean arrived = journey != null && hasEvent(journey.getId(), currentId, "ARRIVAL");
        boolean enterOpen = trackingAlertService.hasActive(
                event.getOperationPlanId(), event.getTourGuideId(), TrackingAlertService.TYPE_GEOFENCE_ENTER);
        boolean exitOpen = trackingAlertService.hasActive(
                event.getOperationPlanId(), event.getTourGuideId(), TrackingAlertService.TYPE_GEOFENCE_EXIT);
        boolean wasInside = enterOpen || (arrived && !exitOpen);

        if (inside && !wasInside) {
            recordEnter(event, journey, geo, distance);
            return;
        }
        if (outside && wasInside) {
            recordExit(event, geo, distance);
        }
    }

    private void recordEnter(
            TelemetryEvent event, VehicleJourney journey, CheckpointGeoRow geo, double distance) {
        VehicleJourney active = journey;
        if (active == null) {
            if (!properties.isAutoStartJourney()) {
                return;
            }
            active = vehicleJourneyService.startJourney(
                    StartJourneyRequest.builder()
                            .operationPlanId(event.getOperationPlanId())
                            .operationVehicleId(event.getOperationVehicleId())
                            .serviceDate(LocalDate.now())
                            .build(),
                    null);
        }

        Instant now = event.getRecordedAt() != null ? event.getRecordedAt() : Instant.now();
        if (checkpointEventRepository
                .findByJourneyIdAndCheckpointIdAndEventType(active.getId(), geo.id(), "ARRIVAL")
                .isEmpty()) {
            String idempotencyKey = active.getId() + ":" + geo.id() + ":ARRIVAL:GEOFENCE";
            try {
                checkpointEventRepository.save(OperationCheckpointEvent.builder()
                        .journeyId(active.getId())
                        .checkpointId(geo.id())
                        .telemetryEventId(event.getId())
                        .eventType("ARRIVAL")
                        .source("GEOFENCE")
                        .idempotencyKey(idempotencyKey)
                        .occurredAt(now)
                        .build());
            } catch (DataIntegrityViolationException ignored) {
                // Concurrent telemetry already persisted the same ARRIVAL.
            }
        }

        sameDestinationArrivalInheritance.inheritFollowingArrivals(
                event.getOperationPlanId(), active, geo.id(), now, null);

        if (!"COMPLETED".equalsIgnoreCase(active.getStatus())
                && !"CANCELLED".equalsIgnoreCase(active.getStatus())) {
            active.setStatus("AT_CHECKPOINT");
            vehicleJourneyRepository.save(active);
        }

        trackingAlertService.raiseOrRefresh(
                event.getOperationPlanId(),
                event.getTourGuideId(),
                TrackingAlertService.TYPE_GEOFENCE_ENTER,
                "INFO",
                "Xe đã đến: " + geo.name(),
                "GPS trong bán kính " + Math.round(distance) + "m của mốc " + geo.name() + ".");
        trackingAlertService.resolveOpen(
                event.getOperationPlanId(),
                event.getTourGuideId(),
                TrackingAlertService.TYPE_GEOFENCE_EXIT,
                "Xe đã trở lại vùng checkpoint");

        log.debug("Geofence ENTER plan={} checkpoint={} distance={}m",
                event.getOperationPlanId(), geo.id(), Math.round(distance));
        publishCheckpointUpdated(event, geo.id(), now);
    }

    private void recordExit(TelemetryEvent event, CheckpointGeoRow geo, double distance) {
        trackingAlertService.raiseOrRefresh(
                event.getOperationPlanId(),
                event.getTourGuideId(),
                TrackingAlertService.TYPE_GEOFENCE_EXIT,
                "WARNING",
                "Xe đã rời vùng: " + geo.name(),
                "GPS cách mốc " + geo.name() + " khoảng " + Math.round(distance) + "m.");
        trackingAlertService.resolveOpen(
                event.getOperationPlanId(),
                event.getTourGuideId(),
                TrackingAlertService.TYPE_GEOFENCE_ENTER,
                "Xe đã rời vùng checkpoint");
        log.debug("Geofence EXIT plan={} checkpoint={} distance={}m",
                event.getOperationPlanId(), geo.id(), Math.round(distance));
    }

    private void publishCheckpointUpdated(TelemetryEvent event, UUID checkpointId, Instant arrivedAt) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("checkpointId", checkpointId.toString());
        payload.put("operationVehicleId", event.getOperationVehicleId().toString());
        payload.put("progressStatus", "ARRIVED");
        payload.put("source", "GEOFENCE");
        payload.put("arrivedAt", arrivedAt.toString());
        trackingSseService.publishEvent(event.getOperationPlanId(), "checkpoint.updated", payload);
    }

    private java.util.Optional<VehicleJourney> findActiveJourney(UUID planId, UUID vehicleId) {
        return vehicleJourneyRepository.findByOperationVehicleId(vehicleId).stream()
                .filter(j -> planId.equals(j.getOperationPlanId()))
                .filter(j -> !"COMPLETED".equalsIgnoreCase(j.getStatus())
                        && !"CANCELLED".equalsIgnoreCase(j.getStatus()))
                .findFirst();
    }

    private UUID currentCheckpointId(List<CheckpointProgressRow> stops, VehicleJourney journey) {
        if (!properties.isRequireCurrentCheckpoint()) {
            return stops.isEmpty() ? null : stops.get(0).id();
        }
        if (journey == null) {
            return stops.get(0).id();
        }
        var events = checkpointEventRepository.findByJourneyId(journey.getId());
        java.util.Set<UUID> completed = new java.util.HashSet<>();
        for (OperationCheckpointEvent event : events) {
            if ("DEPARTURE".equalsIgnoreCase(event.getEventType())) {
                completed.add(event.getCheckpointId());
            }
        }
        for (CheckpointProgressRow stop : stops) {
            if (!completed.contains(stop.id())) {
                return stop.id();
            }
        }
        return null;
    }

    private boolean hasEvent(UUID journeyId, UUID checkpointId, String eventType) {
        return checkpointEventRepository
                .findByJourneyIdAndCheckpointIdAndEventType(journeyId, checkpointId, eventType)
                .isPresent();
    }
}
