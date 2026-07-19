package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.entity.LatestTrackerLocation;
import com.ventourkids.features.tracking.entity.AssignmentTargetType;
import com.ventourkids.features.tracking.entity.OperationCheckpoint;
import com.ventourkids.features.tracking.entity.OperationTrackingPolicy;
import com.ventourkids.features.tracking.entity.TelemetryEvent;
import com.ventourkids.features.tracking.entity.TelemetryEventType;
import com.ventourkids.features.tracking.entity.TelemetryQualityStatus;
import com.ventourkids.features.tracking.entity.TrackerAssignment;
import com.ventourkids.features.tracking.entity.TrackingAlertSeverity;
import com.ventourkids.features.tracking.entity.TrackingAlertType;
import com.ventourkids.features.tracking.entity.TrackingGeofenceState;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.LatestTrackerLocationRepository;
import com.ventourkids.features.tracking.repository.OperationCheckpointRepository;
import com.ventourkids.features.tracking.repository.OperationTrackingPolicyRepository;
import com.ventourkids.features.tracking.repository.OperationVehicleRosterRepository;
import com.ventourkids.features.tracking.repository.TrackingOperationAccessRepository;
import com.ventourkids.features.tracking.repository.TelemetryEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.TrackingGeofenceStateRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class TelemetryLocationProcessor {
    private static final BigDecimal MAX_ACCURACY_METERS = new BigDecimal("100");
    private static final BigDecimal MAX_PLAUSIBLE_SPEED_KPH = new BigDecimal("160");
    private final TelemetryEventRepository telemetryRepository;
    private final TrackerAssignmentRepository assignmentRepository;
    private final LatestTrackerLocationRepository latestRepository;
    private final OperationTrackingPolicyRepository policyRepository;
    private final OperationCheckpointRepository checkpointRepository;
    private final TrackingGeofenceStateRepository geofenceStateRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final TrackingOperationAccessRepository accessRepository;
    private final VehicleJourneyRepository journeyRepository;
    private final TrackingAlertService alertService;
    private final TrackingRealtimeEventPublisher realtimePublisher;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public TelemetryLocationProcessor(
            TelemetryEventRepository telemetryRepository,
            TrackerAssignmentRepository assignmentRepository,
            LatestTrackerLocationRepository latestRepository,
            OperationTrackingPolicyRepository policyRepository,
            OperationCheckpointRepository checkpointRepository,
            TrackingGeofenceStateRepository geofenceStateRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            TrackingOperationAccessRepository accessRepository,
            VehicleJourneyRepository journeyRepository,
            TrackingAlertService alertService,
            TrackingRealtimeEventPublisher realtimePublisher,
            ApplicationEventPublisher eventPublisher,
            ObjectMapper objectMapper) {
        this.telemetryRepository = telemetryRepository;
        this.assignmentRepository = assignmentRepository;
        this.latestRepository = latestRepository;
        this.policyRepository = policyRepository;
        this.checkpointRepository = checkpointRepository;
        this.geofenceStateRepository = geofenceStateRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.accessRepository = accessRepository;
        this.journeyRepository = journeyRepository;
        this.alertService = alertService;
        this.realtimePublisher = realtimePublisher;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onTelemetryAccepted(TelemetryService.TelemetryAcceptedEvent accepted) {
        processById(accepted.telemetryEventId());
    }

    @Transactional
    public void processById(UUID telemetryEventId) {
        TelemetryEvent event = telemetryRepository.findById(telemetryEventId).orElse(null);
        if (event == null || event.getProcessedAt() != null) {
            return;
        }
        TrackerAssignment assignment = event.getAssignmentId() == null
                ? null
                : assignmentRepository.findById(event.getAssignmentId()).orElse(null);

        if (assignment != null && !event.isBuffered()) {
            alertService.resolveByDedupe(TrackingAlertType.OFFLINE,
                    assignment.getId(), event.getDevice().getId(), "Telemetry resumed");
            realtimePublisher.publish(assignment.getOperationPlanId(), "device.state.changed",
                    Map.of("assignmentId", assignment.getId(), "state", event.getDevice().getTrackerState().name(),
                            "changedAt", event.getReceivedAt()));
        }

        if (event.getEventType() == TelemetryEventType.SOS) {
            markAccepted(event);
            if (assignment != null) {
                alertService.openOrUpdate(assignment.getOperationPlanId(), assignment.getId(), event.getDevice().getId(),
                        TrackingAlertType.SOS, TrackingAlertSeverity.CRITICAL,
                        "SOS tá»« thiáº¿t bá»‹ GPS", "Thiáº¿t bá»‹ GPS Ä‘Ă£ gá»­i tĂ­n hiá»‡u SOS.",
                        evidence(event, null), event.getRecordedAt());
            }
            return;
        }
        if (event.getEventType() == TelemetryEventType.HEARTBEAT) {
            markAccepted(event);
            evaluateBattery(event, assignment);
            return;
        }
        if (event.getLatitude() == null || event.getLongitude() == null) {
            markQuality(event, TelemetryQualityStatus.OUTLIER, List.of("MISSING_POSITION"));
            return;
        }
        if (event.getAccuracyMeters() != null
                && event.getAccuracyMeters().compareTo(MAX_ACCURACY_METERS) > 0) {
            markQuality(event, TelemetryQualityStatus.DEGRADED, List.of("LOW_ACCURACY"));
            evaluateBattery(event, assignment);
            return;
        }

        LatestTrackerLocation previous = assignment == null
                ? null
                : latestRepository.findById(assignment.getId()).orElse(null);
        BigDecimal derivedSpeed = deriveSpeed(event, previous);
        event.setDerivedSpeedKph(derivedSpeed);
        if (derivedSpeed != null && derivedSpeed.compareTo(MAX_PLAUSIBLE_SPEED_KPH) > 0) {
            markQuality(event, TelemetryQualityStatus.OUTLIER, List.of("IMPOSSIBLE_JUMP"));
            return;
        }

        boolean advancesLatest = assignment != null
                && (previous == null || event.getRecordedAt().isAfter(previous.getRecordedAt()));
        Position filtered = advancesLatest
                ? smooth(event, previous)
                : new Position(scale(event.getLatitude()), scale(event.getLongitude()));
        event.setFilteredLatitude(filtered.latitude());
        event.setFilteredLongitude(filtered.longitude());
        event.setQualityStatus(TelemetryQualityStatus.ACCEPTED);
        event.setQualityFlags("[]");
        event.setProcessedAt(Instant.now());
        telemetryRepository.save(event);

        if (!advancesLatest) {
            return;
        }
        LatestTrackerLocation latest = upsertLatest(event, assignment, previous);
        realtimePublisher.publish(assignment.getOperationPlanId(), "location.updated", LocationView.from(latest));
        evaluateBattery(event, assignment);
        evaluateSpeed(event, assignment);
        evaluateCheckpoints(event, assignment, latest);
        evaluateSelectedStudentSeparation(event, assignment, latest);
        evaluateStop(event, assignment);
        eventPublisher.publishEvent(new LocationProcessedEvent(assignment.getId(), assignment.getOperationPlanId()));
    }

    private LatestTrackerLocation upsertLatest(
            TelemetryEvent event,
            TrackerAssignment assignment,
            LatestTrackerLocation latest) {
        LatestTrackerLocation target = latest == null ? new LatestTrackerLocation() : latest;
        target.setAssignmentId(assignment.getId());
        target.setTelemetryEventId(event.getId());
        target.setDeviceId(event.getDevice().getId());
        target.setOperationPlanId(assignment.getOperationPlanId());
        target.setTargetType(assignment.getTargetType().name());
        target.setTargetId(assignment.getTargetId());
        target.setLatitude(event.getFilteredLatitude());
        target.setLongitude(event.getFilteredLongitude());
        target.setAccuracyMeters(event.getAccuracyMeters());
        target.setSpeedKph(event.getDerivedSpeedKph() != null ? event.getDerivedSpeedKph() : event.getSpeedKph());
        target.setBatteryLevel(event.getBatteryLevel());
        target.setSignalQuality(event.getSignalQuality());
        target.setQualityStatus(event.getQualityStatus().name());
        target.setRecordedAt(event.getRecordedAt());
        target.setReceivedAt(event.getReceivedAt());
        return latestRepository.save(target);
    }

    private Position smooth(TelemetryEvent current, LatestTrackerLocation previous) {
        List<TelemetryEvent> history = telemetryRepository
                .findTop3ByDeviceAndEventTypeAndQualityStatusInOrderByRecordedAtDesc(
                        current.getDevice(), TelemetryEventType.POSITION,
                        List.of(TelemetryQualityStatus.ACCEPTED));
        List<BigDecimal> latitudes = new ArrayList<>();
        List<BigDecimal> longitudes = new ArrayList<>();
        latitudes.add(current.getLatitude());
        longitudes.add(current.getLongitude());
        history.stream().limit(2).forEach(event -> {
            latitudes.add(event.getFilteredLatitude() != null ? event.getFilteredLatitude() : event.getLatitude());
            longitudes.add(event.getFilteredLongitude() != null ? event.getFilteredLongitude() : event.getLongitude());
        });
        BigDecimal medianLatitude = median(latitudes);
        BigDecimal medianLongitude = median(longitudes);
        if (previous == null) {
            return new Position(scale(medianLatitude), scale(medianLongitude));
        }
        BigDecimal alpha = alpha(current.getAccuracyMeters());
        return new Position(
                scale(previous.getLatitude().multiply(BigDecimal.ONE.subtract(alpha)).add(medianLatitude.multiply(alpha))),
                scale(previous.getLongitude().multiply(BigDecimal.ONE.subtract(alpha)).add(medianLongitude.multiply(alpha))));
    }

    private BigDecimal deriveSpeed(TelemetryEvent event, LatestTrackerLocation previous) {
        if (previous == null || !event.getRecordedAt().isAfter(previous.getRecordedAt())) {
            return event.getSpeedKph();
        }
        long seconds = Duration.between(previous.getRecordedAt(), event.getRecordedAt()).toSeconds();
        if (seconds <= 0) {
            return event.getSpeedKph();
        }
        double meters = GeoMath.distanceMeters(previous.getLatitude(), previous.getLongitude(),
                event.getLatitude(), event.getLongitude());
        return BigDecimal.valueOf(meters / seconds * 3.6).setScale(2, RoundingMode.HALF_UP);
    }

    private void evaluateBattery(TelemetryEvent event, TrackerAssignment assignment) {
        if (assignment == null || event.getBatteryLevel() == null) {
            return;
        }
        if (event.getBatteryLevel() < 20) {
            TrackingAlertSeverity severity = event.getBatteryLevel() < 10
                    ? TrackingAlertSeverity.CRITICAL : TrackingAlertSeverity.WARNING;
            alertService.openOrUpdate(assignment.getOperationPlanId(), assignment.getId(), event.getDevice().getId(),
                    TrackingAlertType.LOW_BATTERY, severity, "Pin GPS yáº¿u",
                    "Pin thiáº¿t bá»‹ GPS cĂ²n " + event.getBatteryLevel() + "%.",
                    Map.of("batteryLevel", event.getBatteryLevel()), event.getRecordedAt());
        } else {
            alertService.resolveByDedupe(TrackingAlertType.LOW_BATTERY,
                    assignment.getId(), event.getDevice().getId(), "Battery recovered");
        }
    }

    private void evaluateSpeed(TelemetryEvent event, TrackerAssignment assignment) {
        BigDecimal limit = policy(assignment.getOperationPlanId()).getSpeedLimitKph();
        List<TelemetryEvent> recent = telemetryRepository
                .findTop3ByDeviceAndEventTypeAndQualityStatusInOrderByRecordedAtDesc(
                        event.getDevice(), TelemetryEventType.POSITION, List.of(TelemetryQualityStatus.ACCEPTED));
        boolean speeding = recent.size() >= 3
                && recent.stream().limit(3)
                .allMatch(sample -> sample.getDerivedSpeedKph() != null
                        && sample.getDerivedSpeedKph().compareTo(limit) > 0);
        if (speeding) {
            alertService.openOrUpdate(assignment.getOperationPlanId(), assignment.getId(), event.getDevice().getId(),
                    TrackingAlertType.SPEEDING, TrackingAlertSeverity.WARNING, "Xe vÆ°á»£t ngÆ°á»¡ng tá»‘c Ä‘á»™",
                    "Tá»‘c Ä‘á»™ Ä‘o Ä‘Æ°á»£c vÆ°á»£t ngÆ°á»¡ng an toĂ n Ä‘Ă£ cáº¥u hĂ¬nh.",
                    Map.of("speedKph", event.getDerivedSpeedKph(), "limitKph", limit), event.getRecordedAt());
        } else if (event.getDerivedSpeedKph() != null && event.getDerivedSpeedKph().compareTo(limit) <= 0) {
            alertService.resolveByDedupe(TrackingAlertType.SPEEDING,
                    assignment.getId(), event.getDevice().getId(), "Speed returned below threshold");
        }
    }

    private void evaluateCheckpoints(
            TelemetryEvent event,
            TrackerAssignment assignment,
            LatestTrackerLocation latest) {
        for (OperationCheckpoint checkpoint : checkpointRepository
                .findByOperationPlanIdOrderBySequenceNo(assignment.getOperationPlanId())) {
            if (checkpoint.getLatitude() == null || checkpoint.getLongitude() == null) {
                continue;
            }
            double distance = GeoMath.distanceMeters(latest.getLatitude(), latest.getLongitude(),
                    checkpoint.getLatitude(), checkpoint.getLongitude());
            TrackingGeofenceState state = geofenceStateRepository
                    .findByAssignmentIdAndFenceTypeAndFenceReferenceId(
                            assignment.getId(), "CHECKPOINT", checkpoint.getId())
                    .orElse(null);
            boolean candidateInside = state != null && state.isInside()
                    ? distance <= checkpoint.getRadiusMeters() + 30D
                    : distance <= checkpoint.getRadiusMeters();
            if (state == null) {
                state = new TrackingGeofenceState();
                state.setOperationPlanId(assignment.getOperationPlanId());
                state.setAssignmentId(assignment.getId());
                state.setFenceType("CHECKPOINT");
                state.setFenceReferenceId(checkpoint.getId());
                state.setInside(false);
                state.setConsecutiveSamples(candidateInside ? 1 : 0);
                state.setCandidateSince(candidateInside ? event.getRecordedAt() : null);
                state.setLastEvaluatedAt(event.getRecordedAt());
                geofenceStateRepository.save(state);
                continue;
            }
            if (candidateInside == state.isInside()) {
                state.setConsecutiveSamples(0);
                state.setCandidateSince(null);
            } else {
                state.setConsecutiveSamples(state.getConsecutiveSamples() + 1);
                if (state.getCandidateSince() == null) {
                    state.setCandidateSince(event.getRecordedAt());
                }
                boolean dwelled = state.getCandidateSince() != null
                        && Duration.between(state.getCandidateSince(), event.getRecordedAt()).toSeconds() >= 10;
                if (state.getConsecutiveSamples() >= 2 || dwelled) {
                    state.setInside(candidateInside);
                    state.setConsecutiveSamples(0);
                    state.setCandidateSince(null);
                    state.setLastTransitionAt(event.getRecordedAt());
                    emitCheckpointTransition(event, assignment, checkpoint, candidateInside, distance);
                }
            }
            state.setLastEvaluatedAt(event.getRecordedAt());
            geofenceStateRepository.save(state);
        }
    }

    private void emitCheckpointTransition(
            TelemetryEvent event,
            TrackerAssignment assignment,
            OperationCheckpoint checkpoint,
            boolean entered,
            double distance) {
        TrackingAlertType type = entered ? TrackingAlertType.GEOFENCE_ENTER : TrackingAlertType.GEOFENCE_EXIT;
        TrackingAlertSeverity severity = TrackingAlertSeverity.INFO;
        if (!entered && assignment.getOperationVehicleId() != null) {
            Optional<VehicleJourney> journey = journeyRepository
                    .findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(
                            assignment.getOperationVehicleId(), List.of("BOARDING", "AT_CHECKPOINT"));
            if (journey.isPresent()) {
                severity = TrackingAlertSeverity.WARNING;
            }
        }
        alertService.openOrUpdate(assignment.getOperationPlanId(), assignment.getId(), event.getDevice().getId(),
                type, severity, entered ? "Xe vĂ o Ä‘iá»ƒm dá»«ng" : "Xe rá»i Ä‘iá»ƒm dá»«ng",
                (entered ? "ÄĂ£ vĂ o " : "ÄĂ£ rá»i ") + checkpoint.getName() + ".",
                Map.of("checkpointId", checkpoint.getId(), "distanceMeters", Math.round(distance)),
                event.getRecordedAt());
        realtimePublisher.publish(assignment.getOperationPlanId(), "checkpoint.updated",
                Map.of("assignmentId", assignment.getId(), "checkpointId", checkpoint.getId(),
                        "candidate", entered ? "ARRIVED" : "DEPARTED", "recordedAt", event.getRecordedAt()));
    }

    private void evaluateStop(TelemetryEvent event, TrackerAssignment assignment) {
        if (assignment.getOperationVehicleId() == null) {
            return;
        }
        Optional<VehicleJourney> journey = journeyRepository
                .findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(
                        assignment.getOperationVehicleId(), List.of("IN_TRANSIT"));
        if (journey.isEmpty()) {
            return;
        }
        OperationTrackingPolicy policy = policy(assignment.getOperationPlanId());
        Instant from = event.getRecordedAt().minusSeconds(policy.getStopSeconds());
        List<TelemetryEvent> samples = telemetryRepository
                .findByAssignmentIdAndRecordedAtBetweenOrderByRecordedAtAsc(
                        assignment.getId(), from, event.getRecordedAt()).stream()
                .filter(sample -> sample.getQualityStatus() == TelemetryQualityStatus.ACCEPTED)
                .filter(sample -> sample.getLatitude() != null && sample.getLongitude() != null)
                .toList();
        TelemetryEvent first = samples.isEmpty() ? null : samples.get(0);
        boolean stopped = first != null
                && Duration.between(first.getRecordedAt(), event.getRecordedAt()).getSeconds()
                >= policy.getStopSeconds() - 30L
                && samples.stream().allMatch(sample -> sample.getDerivedSpeedKph() == null
                        || sample.getDerivedSpeedKph().compareTo(new BigDecimal("3")) < 0)
                && samples.stream().allMatch(sample -> GeoMath.distanceMeters(
                        first.getLatitude(), first.getLongitude(),
                        sample.getLatitude(), sample.getLongitude()) <= 30D);
        boolean outsideCheckpoint = checkpointRepository.findByOperationPlanIdOrderBySequenceNo(
                assignment.getOperationPlanId()).stream()
                .filter(checkpoint -> checkpoint.getLatitude() != null)
                .noneMatch(checkpoint -> GeoMath.distanceMeters(event.getLatitude(), event.getLongitude(),
                        checkpoint.getLatitude(), checkpoint.getLongitude()) <= checkpoint.getRadiusMeters());
        if (stopped && outsideCheckpoint) {
            alertService.openOrUpdate(assignment.getOperationPlanId(), assignment.getId(), event.getDevice().getId(),
                    TrackingAlertType.STOP_TOO_LONG, TrackingAlertSeverity.WARNING, "Stop too long",
                    "Vehicle stayed outside checkpoints longer than configured threshold.",
                    Map.of("stopSeconds", policy.getStopSeconds()), event.getRecordedAt());
        } else {
            alertService.resolveByDedupe(TrackingAlertType.STOP_TOO_LONG,
                    assignment.getId(), event.getDevice().getId(), "Vehicle resumed movement or reached a checkpoint");
        }
    }

    private void evaluateSelectedStudentSeparation(
            TelemetryEvent event,
            TrackerAssignment assignment,
            LatestTrackerLocation wearableLocation) {
        if (assignment.getTargetType() != AssignmentTargetType.SELECTED_STUDENT) {
            return;
        }
        UUID rosterStudentId = assignment.getRosterStudentId() != null
                ? assignment.getRosterStudentId() : assignment.getTargetId();
        if (rosterStudentId == null
                || !accessRepository.hasIndividualTrackerConsent(assignment.getOperationPlanId(), rosterStudentId)) {
            return;
        }
        var vehicleRoster = vehicleRosterRepository
                .findByRosterStudentIdAndOperationPlanIdAndActiveTrue(
                        rosterStudentId, assignment.getOperationPlanId())
                .orElse(null);
        if (vehicleRoster == null) {
            return;
        }
        TrackerAssignment vehicleAssignment = assignmentRepository
                .findByOperationVehicleIdAndActiveTrue(vehicleRoster.getOperationVehicleId())
                .orElse(null);
        if (vehicleAssignment == null) {
            return;
        }
        LatestTrackerLocation vehicleLocation = latestRepository.findById(vehicleAssignment.getId()).orElse(null);
        if (vehicleLocation == null || vehicleLocation.getRecordedAt() == null
                || Duration.between(vehicleLocation.getRecordedAt(), event.getRecordedAt()).abs().toMinutes() > 5) {
            return;
        }
        OperationTrackingPolicy policy = policy(assignment.getOperationPlanId());
        double distance = GeoMath.distanceMeters(
                wearableLocation.getLatitude(), wearableLocation.getLongitude(),
                vehicleLocation.getLatitude(), vehicleLocation.getLongitude());
        boolean inside = distance <= policy.getSelectedStudentRadiusMeters();
        TrackingGeofenceState state = geofenceStateRepository
                .findByAssignmentIdAndFenceTypeAndFenceReferenceId(
                        assignment.getId(), "VEHICLE_PROXIMITY", vehicleRoster.getOperationVehicleId())
                .orElse(null);
        if (state == null) {
            state = new TrackingGeofenceState();
            state.setOperationPlanId(assignment.getOperationPlanId());
            state.setAssignmentId(assignment.getId());
            state.setFenceType("VEHICLE_PROXIMITY");
            state.setFenceReferenceId(vehicleRoster.getOperationVehicleId());
            state.setInside(true);
            state.setConsecutiveSamples(inside ? 0 : 1);
            state.setCandidateSince(inside ? null : event.getRecordedAt());
            state.setLastEvaluatedAt(event.getRecordedAt());
            geofenceStateRepository.save(state);
            return;
        }
        if (inside == state.isInside()) {
            state.setConsecutiveSamples(0);
            state.setCandidateSince(null);
        } else {
            if (state.getCandidateSince() == null
                    || Duration.between(state.getCandidateSince(), event.getRecordedAt()).toSeconds() > 60) {
                state.setCandidateSince(event.getRecordedAt());
                state.setConsecutiveSamples(1);
            } else {
                state.setConsecutiveSamples(state.getConsecutiveSamples() + 1);
            }
            int requiredSamples = inside ? 2 : 3;
            if (state.getConsecutiveSamples() >= requiredSamples) {
                state.setInside(inside);
                state.setConsecutiveSamples(0);
                state.setCandidateSince(null);
                state.setLastTransitionAt(event.getRecordedAt());
                if (!inside) {
                    alertService.openOrUpdate(assignment.getOperationPlanId(), assignment.getId(),
                            event.getDevice().getId(), TrackingAlertType.STUDENT_SEPARATION,
                            TrackingAlertSeverity.CRITICAL, "Student tracker separated from vehicle",
                            "The selected student tracker is outside the configured vehicle safety radius.",
                            Map.of("distanceMeters", Math.round(distance),
                                    "operationVehicleId", vehicleRoster.getOperationVehicleId()),
                            event.getRecordedAt());
                } else {
                    alertService.resolveByDedupe(TrackingAlertType.STUDENT_SEPARATION,
                            assignment.getId(), event.getDevice().getId(), "Student tracker returned to vehicle");
                }
            }
        }
        state.setLastEvaluatedAt(event.getRecordedAt());
        geofenceStateRepository.save(state);
    }

    private OperationTrackingPolicy policy(UUID operationPlanId) {
        return policyRepository.findById(operationPlanId).orElseGet(() -> {
            OperationTrackingPolicy value = new OperationTrackingPolicy();
            value.setOperationPlanId(operationPlanId);
            return policyRepository.save(value);
        });
    }

    private Map<String, Object> evidence(TelemetryEvent event, BigDecimal distance) {
        Map<String, Object> values = new java.util.LinkedHashMap<>();
        values.put("telemetryEventId", event.getId());
        values.put("recordedAt", event.getRecordedAt());
        values.put("positionAvailable", event.getLatitude() != null && event.getLongitude() != null);
        if (distance != null) values.put("distanceMeters", distance);
        return values;
    }

    private void markAccepted(TelemetryEvent event) {
        markQuality(event, TelemetryQualityStatus.ACCEPTED, List.of());
    }

    private void markQuality(TelemetryEvent event, TelemetryQualityStatus status, List<String> flags) {
        event.setQualityStatus(status);
        try {
            event.setQualityFlags(objectMapper.writeValueAsString(flags));
        } catch (Exception ignored) {
            event.setQualityFlags("[]");
        }
        event.setProcessedAt(Instant.now());
        telemetryRepository.save(event);
    }

    private BigDecimal median(List<BigDecimal> values) {
        List<BigDecimal> sorted = values.stream().filter(java.util.Objects::nonNull)
                .sorted(Comparator.naturalOrder()).toList();
        if (sorted.size() % 2 == 1) {
            return sorted.get(sorted.size() / 2);
        }
        return sorted.get(sorted.size() / 2 - 1).add(sorted.get(sorted.size() / 2))
                .divide(BigDecimal.valueOf(2), 8, RoundingMode.HALF_UP);
    }

    private BigDecimal alpha(BigDecimal accuracy) {
        if (accuracy == null || accuracy.compareTo(BigDecimal.TEN) <= 0) return new BigDecimal("0.7");
        if (accuracy.compareTo(new BigDecimal("30")) <= 0) return new BigDecimal("0.5");
        return new BigDecimal("0.3");
    }

    private BigDecimal scale(BigDecimal value) {
        return value.setScale(6, RoundingMode.HALF_UP);
    }

    private record Position(BigDecimal latitude, BigDecimal longitude) {
    }

    public record LocationProcessedEvent(UUID assignmentId, UUID operationPlanId) {
    }

    public record LocationView(
            UUID assignmentId, UUID deviceId, UUID targetId, String targetType,
            BigDecimal latitude, BigDecimal longitude, BigDecimal accuracyMeters,
            BigDecimal speedKph, Integer batteryLevel, Integer signalQuality,
            String qualityStatus, Instant recordedAt, Instant receivedAt) {
        static LocationView from(LatestTrackerLocation value) {
            return new LocationView(value.getAssignmentId(), value.getDeviceId(), value.getTargetId(),
                    value.getTargetType(), value.getLatitude(), value.getLongitude(), value.getAccuracyMeters(),
                    value.getSpeedKph(), value.getBatteryLevel(), value.getSignalQuality(),
                    value.getQualityStatus(), value.getRecordedAt(), value.getReceivedAt());
        }
    }
}
