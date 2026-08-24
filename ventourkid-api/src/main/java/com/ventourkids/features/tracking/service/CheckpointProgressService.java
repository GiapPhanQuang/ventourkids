package com.ventourkids.features.tracking.service;

import com.ventourkids.common.exception.AppException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ventourkids.features.tourclosing.service.TourClosingService;
import com.ventourkids.features.tracking.config.GeofenceCheckpointProperties;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse;
import com.ventourkids.features.tracking.dto.CheckpointProgressResponse.CheckpointStopStatus;
import com.ventourkids.features.tracking.dto.CompleteCheckpointResponse;
import com.ventourkids.features.tracking.dto.ManualCheckpointArrivalRequest;
import com.ventourkids.features.tracking.dto.OpsDto.StartJourneyRequest;
import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import com.ventourkids.management.operationplan.service.OperationPlanExecutionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Guide ticks a checkpoint complete after work at that stop (attendance/livestream).
 * Persists {@code DEPARTURE} on {@code operation_checkpoint_events} (source=GUIDE) per vehicle journey.
 * DROPOFF completion also syncs WF5 closing handover for that vehicle.
 */
@Service
public class CheckpointProgressService {

    private static final Logger log = LoggerFactory.getLogger(CheckpointProgressService.class);

    private final JdbcTemplate jdbcTemplate;
    private final VehicleJourneyRepository vehicleJourneyRepository;
    private final OperationCheckpointEventRepository checkpointEventRepository;
    private final VehicleJourneyService vehicleJourneyService;
    private final OperationPlanExecutionService operationPlanExecutionService;
    private final ObjectProvider<TourClosingService> tourClosingService;
    private final GeofenceCheckpointProperties geofenceCheckpointProperties;
    private final TrackingSseService trackingSseService;
    private final ObjectMapper objectMapper;

    public CheckpointProgressService(
            JdbcTemplate jdbcTemplate,
            VehicleJourneyRepository vehicleJourneyRepository,
            OperationCheckpointEventRepository checkpointEventRepository,
            VehicleJourneyService vehicleJourneyService,
            OperationPlanExecutionService operationPlanExecutionService,
            ObjectProvider<TourClosingService> tourClosingService,
            GeofenceCheckpointProperties geofenceCheckpointProperties,
            TrackingSseService trackingSseService,
            ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.vehicleJourneyRepository = vehicleJourneyRepository;
        this.checkpointEventRepository = checkpointEventRepository;
        this.vehicleJourneyService = vehicleJourneyService;
        this.operationPlanExecutionService = operationPlanExecutionService;
        this.tourClosingService = tourClosingService;
        this.geofenceCheckpointProperties = geofenceCheckpointProperties;
        this.trackingSseService = trackingSseService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public CheckpointProgressResponse getProgress(UUID tourId, UUID operationVehicleId) {
        ensureVehicleOnPlan(tourId, operationVehicleId);
        VehicleJourney journey = findActiveJourney(tourId, operationVehicleId).orElse(null);
        return buildProgress(tourId, operationVehicleId, journey);
    }

    /**
     * Attendance/livestream (and similar stop ops) may run only on the vehicle's current checkpoint.
     * Completed stops stay locked; future/pending stops are rejected until progress reaches them.
     */
    @Transactional(readOnly = true)
    public void assertCheckpointActionsOpen(UUID tourId, UUID operationVehicleId, UUID checkpointId) {
        if (tourId == null || operationVehicleId == null || checkpointId == null) {
            return;
        }
        CheckpointProgressResponse progress = getProgress(tourId, operationVehicleId);
        boolean completed = progress.checkpoints().stream()
                .anyMatch(c -> checkpointId.equals(c.id()) && "COMPLETED".equals(c.status()));
        if (completed) {
            throw new AppException(
                    "CP_ACTIONS_LOCKED",
                    "Mốc này đã hoàn thành — không mở lại điểm danh/livestream",
                    HttpStatus.CONFLICT);
        }
        if (progress.currentCheckpointId() != null
                && progress.currentCheckpointId().equals(checkpointId)) {
            return;
        }
        if (isOpenOnSameDestination(progress, checkpointId)) {
            return;
        }
        throw new AppException(
                "CP_NOT_CURRENT",
                "Chỉ thao tác mốc hiện tại"
                        + (progress.currentCheckpointName() != null
                        ? ": " + progress.currentCheckpointName()
                        : ""),
                HttpStatus.CONFLICT);
    }

    /**
     * Multiple NORMAL stops can share one destination (e.g. visit 09:00 + lunch 10:00).
     * After the vehicle has arrived at that destination, boarding/attendance for later
     * stops at the same place must be usable without completing the first activity first.
     */
    private static boolean isOpenOnSameDestination(
            CheckpointProgressResponse progress, UUID checkpointId) {
        UUID currentId = progress.currentCheckpointId();
        if (currentId == null) {
            return false;
        }
        CheckpointStopStatus current = findStop(progress, currentId);
        CheckpointStopStatus target = findStop(progress, checkpointId);
        if (current == null || target == null) {
            return false;
        }
        if (isTerminalKind(current.kind()) || isTerminalKind(target.kind())) {
            return false;
        }
        if (current.destinationId() == null
                || !current.destinationId().equals(target.destinationId())) {
            return false;
        }
        return !"COMPLETED".equalsIgnoreCase(target.status())
                && ("CURRENT".equalsIgnoreCase(current.status())
                        || "ARRIVED".equalsIgnoreCase(current.status()));
    }

    private static CheckpointStopStatus findStop(CheckpointProgressResponse progress, UUID id) {
        return progress.checkpoints().stream()
                .filter(stop -> id.equals(stop.id()))
                .findFirst()
                .orElse(null);
    }

    private static boolean isTerminalKind(String kind) {
        return kind != null
                && ("PICKUP".equalsIgnoreCase(kind) || "DROPOFF".equalsIgnoreCase(kind));
    }

    @Transactional
    public CompleteCheckpointResponse completeCheckpoint(
            UUID actorId,
            UUID tourId,
            UUID operationVehicleId,
            UUID checkpointId) {
        ensureVehicleOnPlan(tourId, operationVehicleId);
        CheckpointRow target = loadCheckpoint(tourId, checkpointId);
        VehicleJourney journey = ensureActiveJourney(tourId, operationVehicleId, actorId);

        CheckpointProgressResponse before = buildProgress(tourId, operationVehicleId, journey);
        if (before.checkpoints().stream()
                .anyMatch(c -> c.id().equals(checkpointId) && "COMPLETED".equals(c.status()))) {
            boolean dropoff = isDropoffKind(target.kind());
            // Idempotent re-complete still backfills WF5 handover if a prior sync failed.
            if (dropoff) {
                syncClosingHandoverAfterDropoff(tourId, operationVehicleId, actorId, checkpointId);
            }
            return toCompleteResponse(
                    tourId, operationVehicleId, journey.getId(), target, Instant.now(), before, dropoff);
        }
        if (before.currentCheckpointId() == null
                || !before.currentCheckpointId().equals(checkpointId)) {
            throw new AppException(
                    "CP_NOT_CURRENT",
                    "Chỉ thao tác mốc hiện tại"
                            + (before.currentCheckpointName() != null
                            ? ": " + before.currentCheckpointName()
                            : ""),
                    HttpStatus.CONFLICT);
        }

        ensureRequiredAttendanceDone(tourId, checkpointId, operationVehicleId);

        if (geofenceCheckpointProperties.isRequireArrivalBeforeComplete()) {
            ensureArrivalRecorded(journey.getId(), checkpointId);
        }

        Instant now = Instant.now();
        String idempotencyKey = journey.getId() + ":" + checkpointId + ":DEPARTURE:GUIDE";
        if (checkpointEventRepository.findByIdempotencyKey(idempotencyKey).isEmpty()) {
            checkpointEventRepository.save(OperationCheckpointEvent.builder()
                    .journeyId(journey.getId())
                    .checkpointId(checkpointId)
                    .actorAccountId(actorId)
                    .eventType("DEPARTURE")
                    .source("GUIDE")
                    .idempotencyKey(idempotencyKey)
                    .occurredAt(now)
                    .build());
        }

        if (!"AT_CHECKPOINT".equalsIgnoreCase(journey.getStatus())
                && !"ARRIVED".equalsIgnoreCase(journey.getStatus())
                && !"COMPLETED".equalsIgnoreCase(journey.getStatus())) {
            journey.setStatus("AT_CHECKPOINT");
            vehicleJourneyRepository.save(journey);
        }

        boolean dropoff = isDropoffKind(target.kind());
        if (dropoff) {
            syncClosingHandoverAfterDropoff(tourId, operationVehicleId, actorId, checkpointId);
        }

        CheckpointProgressResponse after = buildProgress(tourId, operationVehicleId, journey);
        return toCompleteResponse(
                tourId, operationVehicleId, journey.getId(), target, now, after, dropoff);
    }

    /**
     * Records a human-confirmed arrival only when GPS/geofence is unavailable or inconclusive.
     * It advances no checkpoint and retains both the actor and a required reason for audit.
     */
    @Transactional
    public CheckpointProgressResponse recordManualArrival(
            UUID actorId,
            UUID tourId,
            UUID operationVehicleId,
            UUID checkpointId,
            ManualCheckpointArrivalRequest request) {
        ensureVehicleOnPlan(tourId, operationVehicleId);
        loadCheckpoint(tourId, checkpointId);
        String reason = request.reason().trim();
        VehicleJourney journey = ensureActiveJourney(tourId, operationVehicleId, actorId);
        CheckpointProgressResponse before = buildProgress(tourId, operationVehicleId, journey);
        if (before.currentCheckpointId() == null || !before.currentCheckpointId().equals(checkpointId)) {
            throw new AppException("CP_NOT_CURRENT", "Chỉ xác nhận mốc hiện tại", HttpStatus.CONFLICT);
        }
        boolean alreadyArrived = before.checkpoints().stream()
                .anyMatch(c -> checkpointId.equals(c.id()) && "ARRIVED".equals(c.status()));
        if (!alreadyArrived) {
            checkpointEventRepository.save(OperationCheckpointEvent.builder()
                    .journeyId(journey.getId())
                    .checkpointId(checkpointId)
                    .actorAccountId(actorId)
                    .eventType("ARRIVAL")
                    .source("GUIDE_MANUAL")
                    .manualReason(reason)
                    .idempotencyKey(journey.getId() + ":" + checkpointId + ":ARRIVAL:GUIDE_MANUAL")
                    .occurredAt(Instant.now())
                    .build());
        }
        if (!"COMPLETED".equalsIgnoreCase(journey.getStatus())
                && !"CANCELLED".equalsIgnoreCase(journey.getStatus())) {
            journey.setStatus("AT_CHECKPOINT");
            vehicleJourneyRepository.save(journey);
        }
        CheckpointProgressResponse progress = buildProgress(tourId, operationVehicleId, journey);
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("checkpointId", checkpointId.toString());
        payload.put("progressStatus", "ARRIVED");
        payload.put("source", "GUIDE_MANUAL");
        trackingSseService.publishEvent(tourId, "checkpoint.updated", payload);
        return progress;
    }

    private void syncClosingHandoverAfterDropoff(
            UUID tourId, UUID operationVehicleId, UUID actorId, UUID dropoffCheckpointId) {
        TourClosingService closing = tourClosingService.getIfAvailable();
        if (closing == null) {
            return;
        }
        try {
            closing.syncHandoverAfterDropoff(tourId, operationVehicleId, actorId, dropoffCheckpointId);
            // After this (outer) TX commits so DEPARTURE is visible — not from the handover REQUIRES_NEW TX.
            closing.requestAutoCompleteAfterCommit(tourId, actorId);
        } catch (RuntimeException ex) {
            // Checkpoint completion must not roll back if closing sync fails — Guide can still open checklist.
            log.warn("WF5 closing handover sync after DROPOFF failed for tour={} vehicle={}: {}",
                    tourId, operationVehicleId, ex.getMessage());
        }
    }

    private static boolean isDropoffKind(String kind) {
        return kind != null && "DROPOFF".equalsIgnoreCase(kind.trim());
    }

    private void ensureRequiredAttendanceDone(
            UUID tourId, UUID checkpointId, UUID operationVehicleId) {
        List<Map<String, Object>> required = jdbcTemplate.queryForList("""
                SELECT i.id, i.title
                FROM operation_plan_items i
                WHERE i.operation_plan_id = ?
                  AND i.anchor_checkpoint_id = ?
                  AND i.item_kind = 'ATTENDANCE'
                  AND i.required = true
                  AND (i.operation_vehicle_id IS NULL OR i.operation_vehicle_id = ?)
                ORDER BY i.sort_order
                """, tourId, checkpointId, operationVehicleId);
        List<String> incomplete = new ArrayList<>();
        for (Map<String, Object> row : required) {
            UUID planItemId = (UUID) row.get("id");
            String status = operationPlanExecutionService.guideExecutionStatus(
                    "ATTENDANCE", planItemId, operationVehicleId, List.of(operationVehicleId));
            if (!"COMPLETED".equals(status)) {
                incomplete.add(String.valueOf(row.get("title")));
            }
        }
        if (!incomplete.isEmpty()) {
            throw new AppException(
                    "CP_ATTENDANCE_REQUIRED",
                    "Chưa hoàn thành điểm danh bắt buộc tại mốc này: " + String.join(", ", incomplete),
                    HttpStatus.CONFLICT);
        }
    }

    private CheckpointProgressResponse buildProgress(
            UUID tourId, UUID operationVehicleId, VehicleJourney journey) {
        List<CheckpointRow> stops = jdbcTemplate.query("""
                SELECT oc.id, oc.sort_order, oc.kind, oc.name, dest.id AS destination_id
                FROM operation_checkpoints oc
                LEFT JOIN activity_templates act ON act.id = oc.activity_id
                LEFT JOIN destinations dest ON dest.id = act.destination_id
                WHERE oc.operation_plan_id = ?
                ORDER BY oc.sort_order ASC, oc.name ASC
                """,
                (rs, rowNum) -> new CheckpointRow(
                        rs.getObject("id", UUID.class),
                        rs.getInt("sort_order"),
                        rs.getString("kind"),
                        rs.getString("name"),
                        rs.getObject("destination_id", UUID.class)),
                tourId);

        Map<UUID, Instant> arrivedAtByCheckpoint = new HashMap<>();
        Map<UUID, Instant> completedAtByCheckpoint = new HashMap<>();
        if (journey != null) {
            for (OperationCheckpointEvent event : checkpointEventRepository.findByJourneyId(journey.getId())) {
                if ("ARRIVAL".equalsIgnoreCase(event.getEventType())) {
                    arrivedAtByCheckpoint.putIfAbsent(event.getCheckpointId(), event.getOccurredAt());
                } else if ("DEPARTURE".equalsIgnoreCase(event.getEventType())) {
                    completedAtByCheckpoint.putIfAbsent(event.getCheckpointId(), event.getOccurredAt());
                }
            }
        }

        List<CheckpointStopStatus> statuses = new ArrayList<>();
        UUID currentId = null;
        String currentName = null;
        UUID nextId = null;
        String nextName = null;
        boolean foundActive = false;
        for (CheckpointRow stop : stops) {
            Instant completedAt = completedAtByCheckpoint.get(stop.id());
            Instant arrivedAt = arrivedAtByCheckpoint.get(stop.id());
            String status;
            if (completedAt != null) {
                status = "COMPLETED";
            } else if (arrivedAt != null) {
                status = "ARRIVED";
                if (!foundActive) {
                    foundActive = true;
                    currentId = stop.id();
                    currentName = stop.name();
                }
            } else if (!foundActive) {
                status = "CURRENT";
                foundActive = true;
                currentId = stop.id();
                currentName = stop.name();
            } else {
                status = "PENDING";
                if (nextId == null) {
                    nextId = stop.id();
                    nextName = stop.name();
                }
            }
            statuses.add(new CheckpointStopStatus(
                    stop.id(),
                    stop.sortOrder(),
                    stop.kind(),
                    stop.name(),
                    stop.destinationId(),
                    status,
                    arrivedAt,
                    completedAt));
        }

        return new CheckpointProgressResponse(
                tourId,
                operationVehicleId,
                journey == null ? null : journey.getId(),
                currentId,
                currentName,
                nextId,
                nextName,
                statuses);
    }

    private CompleteCheckpointResponse toCompleteResponse(
            UUID tourId,
            UUID operationVehicleId,
            UUID journeyId,
            CheckpointRow completed,
            Instant completedAt,
            CheckpointProgressResponse progress,
            boolean promptTourClosing) {
        return new CompleteCheckpointResponse(
                tourId,
                operationVehicleId,
                journeyId,
                completed.id(),
                completed.name(),
                completed.kind(),
                completedAt,
                progress.currentCheckpointId(),
                progress.currentCheckpointName(),
                progress.nextCheckpointId(),
                progress.nextCheckpointName(),
                promptTourClosing);
    }

    private java.util.Optional<VehicleJourney> findActiveJourney(UUID tourId, UUID operationVehicleId) {
        return vehicleJourneyRepository.findByOperationVehicleId(operationVehicleId).stream()
                .filter(j -> tourId.equals(j.getOperationPlanId()))
                .filter(j -> !"COMPLETED".equalsIgnoreCase(j.getStatus())
                        && !"CANCELLED".equalsIgnoreCase(j.getStatus()))
                .findFirst();
    }

    private VehicleJourney ensureActiveJourney(UUID tourId, UUID operationVehicleId, UUID actorId) {
        return findActiveJourney(tourId, operationVehicleId)
                .orElseGet(() -> vehicleJourneyService.startJourney(
                        StartJourneyRequest.builder()
                                .operationPlanId(tourId)
                                .operationVehicleId(operationVehicleId)
                                .serviceDate(LocalDate.now())
                                .build(),
                        actorId));
    }

    private void ensureVehicleOnPlan(UUID tourId, UUID operationVehicleId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_vehicles
                WHERE id = ? AND operation_plan_id = ?
                """, Integer.class, operationVehicleId, tourId);
        if (count == null || count == 0) {
            throw new AppException(
                    "CP_VEHICLE_NOT_FOUND",
                    "Vehicle does not belong to this tour",
                    HttpStatus.NOT_FOUND);
        }
    }

    private CheckpointRow loadCheckpoint(UUID tourId, UUID checkpointId) {
        List<CheckpointRow> rows = jdbcTemplate.query("""
                SELECT id, sort_order, kind, name
                FROM operation_checkpoints
                WHERE id = ? AND operation_plan_id = ?
                """,
                (rs, rowNum) -> new CheckpointRow(
                        rs.getObject("id", UUID.class),
                        rs.getInt("sort_order"),
                        rs.getString("kind"),
                        rs.getString("name"),
                        null),
                checkpointId,
                tourId);
        if (rows.isEmpty()) {
            throw new AppException(
                    "CP_CHECKPOINT_NOT_FOUND",
                    "Checkpoint not found on this tour",
                    HttpStatus.NOT_FOUND);
        }
        return rows.get(0);
    }

    private void ensureArrivalRecorded(UUID journeyId, UUID checkpointId) {
        if (checkpointEventRepository
                .findByJourneyIdAndCheckpointIdAndEventType(journeyId, checkpointId, "ARRIVAL")
                .isEmpty()) {
            throw new AppException(
                    "CP_ARRIVAL_REQUIRED",
                    "Xe chưa được xác nhận đến mốc này qua GPS — không thể hoàn thành",
                    HttpStatus.CONFLICT);
        }
    }

    private record CheckpointRow(UUID id, int sortOrder, String kind, String name, UUID destinationId) {
    }
}
