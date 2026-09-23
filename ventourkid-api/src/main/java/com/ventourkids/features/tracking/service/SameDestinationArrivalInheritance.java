package com.ventourkids.features.tracking.service;

import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;
import com.ventourkids.features.tracking.entity.VehicleJourney;
import com.ventourkids.features.tracking.repository.OperationCheckpointEventRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository;
import com.ventourkids.features.tracking.repository.TrackingQueryJdbcRepository.CheckpointProgressRow;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Rule B: after ARRIVAL (or when leaving a stop via DEPARTURE), auto-ARRIVAL following
 * checkpoints that share the same non-null {@code destinationId} until the destination changes.
 * Returning later to the same place (after a different destination) still needs a fresh ARRIVAL.
 */
@Component
public class SameDestinationArrivalInheritance {

    public static final String SOURCE = "SYSTEM";
    public static final String IDEMPOTENCY_SUFFIX = "ARRIVAL:SYSTEM_SAME_DEST";

    private final TrackingQueryJdbcRepository trackingQueryJdbcRepository;
    private final OperationCheckpointEventRepository checkpointEventRepository;

    public SameDestinationArrivalInheritance(
            TrackingQueryJdbcRepository trackingQueryJdbcRepository,
            OperationCheckpointEventRepository checkpointEventRepository) {
        this.trackingQueryJdbcRepository = trackingQueryJdbcRepository;
        this.checkpointEventRepository = checkpointEventRepository;
    }

    /**
     * Writes inherited ARRIVAL for each consecutive following stop with the same destination
     * as {@code fromCheckpointId}. No-op when destination is null or the next stop differs.
     */
    public int inheritFollowingArrivals(
            UUID tourId,
            VehicleJourney journey,
            UUID fromCheckpointId,
            Instant occurredAt,
            UUID actorAccountId) {
        if (tourId == null || journey == null || journey.getId() == null || fromCheckpointId == null) {
            return 0;
        }
        List<CheckpointProgressRow> stops = trackingQueryJdbcRepository.findCheckpointsByPlan(tourId);
        int fromIndex = -1;
        for (int i = 0; i < stops.size(); i++) {
            if (fromCheckpointId.equals(stops.get(i).id())) {
                fromIndex = i;
                break;
            }
        }
        if (fromIndex < 0) {
            return 0;
        }
        UUID destinationId = stops.get(fromIndex).destinationId();
        if (destinationId == null) {
            return 0;
        }

        Instant at = occurredAt != null ? occurredAt : Instant.now();
        int inherited = 0;
        for (int i = fromIndex + 1; i < stops.size(); i++) {
            CheckpointProgressRow stop = stops.get(i);
            if (!destinationId.equals(stop.destinationId())) {
                break;
            }
            if (inheritOne(journey.getId(), stop.id(), at, actorAccountId)) {
                inherited++;
            }
        }
        return inherited;
    }

    private boolean inheritOne(UUID journeyId, UUID checkpointId, Instant occurredAt, UUID actorAccountId) {
        if (checkpointEventRepository
                .findByJourneyIdAndCheckpointIdAndEventType(journeyId, checkpointId, "ARRIVAL")
                .isPresent()) {
            return false;
        }
        String idempotencyKey = journeyId + ":" + checkpointId + ":" + IDEMPOTENCY_SUFFIX;
        if (checkpointEventRepository.findByIdempotencyKey(idempotencyKey).isPresent()) {
            return false;
        }
        try {
            checkpointEventRepository.save(OperationCheckpointEvent.builder()
                    .journeyId(journeyId)
                    .checkpointId(checkpointId)
                    .actorAccountId(actorAccountId)
                    .eventType("ARRIVAL")
                    .source(SOURCE)
                    .idempotencyKey(idempotencyKey)
                    .occurredAt(occurredAt)
                    .build());
            return true;
        } catch (DataIntegrityViolationException ignored) {
            return false;
        }
    }
}
