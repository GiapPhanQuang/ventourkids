package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.features.tracking.config.GeofenceCheckpointProperties;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
import com.ventourkids.features.tracking.dto.OpsDto.StartJourneyRequest;
import com.ventourkids.features.tracking.entity.GpsDevice;
import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import com.ventourkids.management.operationplan.entity.OperationCheckpoint;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class GeofenceCheckpointService {

    private final GeofenceCheckpointProperties properties;
    private final CheckpointProgressService checkpointProgressService;
    private final VehicleJourneyService vehicleJourneyService;
    private final VehicleJourneyRepository vehicleJourneyRepository;
    private final OperationCheckpointEventRepository checkpointEventRepository;
    private final TrackingSseService trackingSseService;
    private final ObjectMapper objectMapper;

    /**
     * Persists {@code ARRIVAL}/{@code GEOFENCE} when a vehicle tracker enters a checkpoint geofence.
     *
     * @return true when a new arrival event was recorded
     */
    @Transactional
    public boolean recordArrivalIfEligible(
            TrackerAssignment assignment,
            GpsDevice device,
            TelemetryEvent event,
            OperationCheckpoint checkpoint) {
        if (!properties.isEnabled()) {
            return false;
        }
        if (assignment == null || checkpoint == null || event == null) {
            return false;
        }
        if (!"VEHICLE".equalsIgnoreCase(assignment.getTargetType())) {
            return false;
        }
        UUID planId = assignment.getOperationPlanId();
        UUID vehicleId = assignment.getOperationVehicleId();
        if (planId == null || vehicleId == null) {
            return false;
        }

        VehicleJourney journey = resolveJourney(planId, vehicleId);
        if (journey == null) {
            log.debug("Skipping geofence arrival — no active journey for vehicle {} on plan {}", vehicleId, planId);
            return false;
        }

        if (properties.isRequireCurrentCheckpoint()) {
            CheckpointProgressResponse progress = checkpointProgressService.getProgress(planId, vehicleId);
            if (progress.currentCheckpointId() == null
                    || !progress.currentCheckpointId().equals(checkpoint.getId())) {
                log.debug(
                        "Skipping geofence arrival for checkpoint {} — current is {}",
                        checkpoint.getId(),
                        progress.currentCheckpointId());
                return false;
            }
        }

        String idempotencyKey = journey.getId() + ":" + checkpoint.getId() + ":ARRIVAL:GEOFENCE";
        if (checkpointEventRepository.existsByIdempotencyKey(idempotencyKey)) {
            return false;
        }

        Instant occurredAt = event.getRecordedAt() != null ? event.getRecordedAt() : Instant.now();
        checkpointEventRepository.save(OperationCheckpointEvent.builder()
                .journeyId(journey.getId())
                .checkpointId(checkpoint.getId())
                .telemetryEventId(event.getId())
                .eventType("ARRIVAL")
                .source("GEOFENCE")
                .idempotencyKey(idempotencyKey)
                .occurredAt(occurredAt)
                .build());

        if (!"COMPLETED".equalsIgnoreCase(journey.getStatus())
                && !"CANCELLED".equalsIgnoreCase(journey.getStatus())) {
            journey.setStatus("AT_CHECKPOINT");
            vehicleJourneyRepository.save(journey);
        }

        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("checkpointId", checkpoint.getId().toString());
        payload.put("progressStatus", "ARRIVED");
        payload.put("arrivedAt", occurredAt.toString());
        payload.put("source", "GEOFENCE");
        trackingSseService.publishEvent(planId, "checkpoint.updated", payload);

        log.info(
                "Recorded geofence ARRIVAL for checkpoint {} vehicle {} on plan {}",
                checkpoint.getId(),
                vehicleId,
                planId);
        return true;
    }

    private VehicleJourney resolveJourney(UUID planId, UUID vehicleId) {
        List<VehicleJourney> journeys = vehicleJourneyRepository.findByOperationVehicleId(vehicleId);
        VehicleJourney active = journeys.stream()
                .filter(j -> planId.equals(j.getOperationPlanId()))
                .filter(j -> !"COMPLETED".equalsIgnoreCase(j.getStatus())
                        && !"CANCELLED".equalsIgnoreCase(j.getStatus()))
                .findFirst()
                .orElse(null);
        if (active != null) {
            return active;
        }
        if (!properties.isAutoStartJourney()) {
            return null;
        }
        return vehicleJourneyService.startJourney(
                StartJourneyRequest.builder()
                        .operationPlanId(planId)
                        .operationVehicleId(vehicleId)
                        .serviceDate(LocalDate.now())
                        .build(),
                null);
    }
}
