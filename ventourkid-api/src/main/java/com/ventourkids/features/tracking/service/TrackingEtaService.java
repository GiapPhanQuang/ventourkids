package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.dto.RouteEtaDto;
import com.ventourkids.features.tracking.entity.LatestTrackerLocation;
import com.ventourkids.features.tracking.entity.OperationCheckpoint;
import com.ventourkids.features.tracking.entity.OperationTrackingPolicy;
import com.ventourkids.features.tracking.entity.TrackingAlertSeverity;
import com.ventourkids.features.tracking.entity.TrackingAlertType;
import com.ventourkids.features.tracking.entity.TrackingEtaSnapshot;
import com.ventourkids.features.tracking.repository.LatestTrackerLocationRepository;
import com.ventourkids.features.tracking.repository.OperationCheckpointRepository;
import com.ventourkids.features.tracking.repository.OperationTrackingPolicyRepository;
import com.ventourkids.features.tracking.repository.TrackingEtaSnapshotRepository;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.TrackerAssignmentRepository;
import com.ventourkids.features.tracking.repository.VehicleJourneyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class TrackingEtaService {
    private final LatestTrackerLocationRepository latestRepository;
    private final OperationCheckpointRepository checkpointRepository;
    private final OperationTrackingPolicyRepository policyRepository;
    private final TrackingEtaSnapshotRepository etaRepository;
    private final RouteEtaService routeEtaService;
    private final TrackingAlertService alertService;
    private final TrackingRealtimeEventPublisher realtimePublisher;
    private final TrackerAssignmentRepository assignmentRepository;
    private final VehicleJourneyRepository journeyRepository;
    private final OperationCheckpointEventRepository checkpointEventRepository;

    public TrackingEtaService(
            LatestTrackerLocationRepository latestRepository,
            OperationCheckpointRepository checkpointRepository,
            OperationTrackingPolicyRepository policyRepository,
            TrackingEtaSnapshotRepository etaRepository,
            RouteEtaService routeEtaService,
            TrackingAlertService alertService,
            TrackingRealtimeEventPublisher realtimePublisher,
            TrackerAssignmentRepository assignmentRepository,
            VehicleJourneyRepository journeyRepository,
            OperationCheckpointEventRepository checkpointEventRepository) {
        this.latestRepository = latestRepository;
        this.checkpointRepository = checkpointRepository;
        this.policyRepository = policyRepository;
        this.etaRepository = etaRepository;
        this.routeEtaService = routeEtaService;
        this.alertService = alertService;
        this.realtimePublisher = realtimePublisher;
        this.assignmentRepository = assignmentRepository;
        this.journeyRepository = journeyRepository;
        this.checkpointEventRepository = checkpointEventRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateEta(TelemetryLocationProcessor.LocationProcessedEvent event) {
        LatestTrackerLocation latest = latestRepository.findById(event.assignmentId()).orElse(null);
        if (latest == null) {
            return;
        }
        OperationCheckpoint checkpoint = nextCheckpoint(event.operationPlanId(), event.assignmentId());
        if (checkpoint == null) {
            return;
        }
        TrackingEtaSnapshot existing = etaRepository.findById(event.assignmentId()).orElse(null);
        if (!shouldRefresh(existing, latest, checkpoint)) {
            return;
        }

        RouteEtaDto route = routeEtaService.routeEta(latest.getLatitude(), latest.getLongitude(),
                checkpoint.getLatitude(), checkpoint.getLongitude());
        Instant now = Instant.now();
        TrackingEtaSnapshot snapshot = existing == null ? new TrackingEtaSnapshot() : existing;
        boolean sameCheckpoint = existing != null && checkpoint.getId().equals(existing.getCheckpointId());
        snapshot.setAssignmentId(event.assignmentId());
        snapshot.setCheckpointId(checkpoint.getId());
        snapshot.setOriginLatitude(latest.getLatitude());
        snapshot.setOriginLongitude(latest.getLongitude());
        snapshot.setCalculatedAt(now);
        if (route.degraded() || route.durationSeconds() == null || route.distanceMeters() == null) {
            boolean canUseStale = sameCheckpoint
                    && snapshot.getLastSuccessfulAt() != null
                    && snapshot.getLastSuccessfulAt().isAfter(now.minus(Duration.ofMinutes(5)));
            snapshot.setProviderStatus(canUseStale ? "STALE" : "UNAVAILABLE");
            if (!canUseStale) {
                snapshot.setDistanceMeters(null);
                snapshot.setDurationSeconds(null);
                snapshot.setEstimatedArrivalAt(null);
                snapshot.setDelayed(false);
            }
        } else {
            snapshot.setProviderStatus("READY");
            snapshot.setLastSuccessfulAt(now);
            snapshot.setDistanceMeters(BigDecimal.valueOf(route.distanceMeters()));
            snapshot.setDurationSeconds(BigDecimal.valueOf(route.durationSeconds()));
            Instant estimatedArrival = now.plusSeconds(route.durationSeconds());
            snapshot.setEstimatedArrivalAt(estimatedArrival);
            OperationTrackingPolicy policy = policyRepository.findById(event.operationPlanId()).orElse(null);
            int delayMinutes = policy == null ? 10 : policy.getEtaDelayMinutes();
            boolean delayed = checkpoint.getPlannedArrivalAt() != null
                    && estimatedArrival.isAfter(checkpoint.getPlannedArrivalAt().plus(Duration.ofMinutes(delayMinutes)));
            snapshot.setDelayed(delayed);
            if (delayed) {
                alertService.openOrUpdate(event.operationPlanId(), event.assignmentId(), latest.getDeviceId(),
                        TrackingAlertType.ETA_DELAY, TrackingAlertSeverity.WARNING,
                        "Dự kiến đến trễ", "ETA hiện tại trễ hơn thời gian kế hoạch.",
                        Map.of("checkpointId", checkpoint.getId(), "estimatedArrivalAt", estimatedArrival,
                                "plannedArrivalAt", checkpoint.getPlannedArrivalAt()), now);
            } else {
                alertService.resolveByDedupe(TrackingAlertType.ETA_DELAY,
                        event.assignmentId(), latest.getDeviceId(), "ETA returned within the planned threshold");
            }
        }
        TrackingEtaSnapshot saved = etaRepository.save(snapshot);
        realtimePublisher.publish(event.operationPlanId(), "eta.updated", EtaView.from(saved));
    }

    private boolean shouldRefresh(
            TrackingEtaSnapshot existing,
            LatestTrackerLocation latest,
            OperationCheckpoint checkpoint) {
        if (existing == null || !checkpoint.getId().equals(existing.getCheckpointId())) {
            return true;
        }
        if (existing.getCalculatedAt() == null
                || existing.getCalculatedAt().isBefore(Instant.now().minusSeconds(60))) {
            return true;
        }
        return GeoMath.distanceMeters(existing.getOriginLatitude(), existing.getOriginLongitude(),
                latest.getLatitude(), latest.getLongitude()) >= 250D;
    }

    private OperationCheckpoint nextCheckpoint(
            java.util.UUID operationPlanId,
            java.util.UUID assignmentId) {
        List<OperationCheckpoint> checkpoints = checkpointRepository.findByOperationPlanIdOrderBySequenceNo(operationPlanId);
        var assignment = assignmentRepository.findById(assignmentId).orElse(null);
        if (assignment == null || assignment.getOperationVehicleId() == null) {
            return null;
        }
        var journey = journeyRepository.findFirstByOperationVehicleIdAndStatusInOrderByCreatedAtDesc(
                assignment.getOperationVehicleId(),
                List.of("READY", "BOARDING", "IN_TRANSIT", "AT_CHECKPOINT", "ARRIVED")).orElse(null);
        if (journey != null && "ARRIVED".equals(journey.getStatus())) {
            return null;
        }
        Set<java.util.UUID> completed = journey == null
                ? Set.of()
                : checkpointEventRepository.findConfirmedArrivalCheckpointIds(journey.getId());
        return checkpoints.stream()
                .filter(checkpoint -> checkpoint.getLatitude() != null && checkpoint.getLongitude() != null)
                .filter(checkpoint -> !completed.contains(checkpoint.getId()))
                .filter(checkpoint -> journey == null
                        || journey.getDepartedAt() == null
                        || checkpoint.getSequenceNo() > 1
                        || !checkpoint.getCheckpointType().startsWith("SCHOOL_"))
                .min(Comparator.comparingInt(OperationCheckpoint::getSequenceNo))
                .orElse(null);
    }

    public record EtaView(
            java.util.UUID assignmentId,
            java.util.UUID checkpointId,
            BigDecimal distanceMeters,
            BigDecimal durationSeconds,
            Instant estimatedArrivalAt,
            boolean delayed,
            String providerStatus,
            Instant calculatedAt) {
        static EtaView from(TrackingEtaSnapshot value) {
            return new EtaView(value.getAssignmentId(), value.getCheckpointId(), value.getDistanceMeters(),
                    value.getDurationSeconds(), value.getEstimatedArrivalAt(), value.isDelayed(),
                    value.getProviderStatus(), value.getCalculatedAt());
        }
    }
}
