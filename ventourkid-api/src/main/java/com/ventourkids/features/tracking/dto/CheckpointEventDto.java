package com.ventourkids.features.tracking.dto;

import com.ventourkids.features.tracking.entity.OperationCheckpointEvent;

import java.time.Instant;
import java.util.UUID;

public record CheckpointEventDto(
        UUID id,
        UUID journeyId,
        UUID checkpointId,
        UUID actorAccountId,
        String eventType,
        String source,
        Instant occurredAt) {
    public static CheckpointEventDto from(OperationCheckpointEvent value) {
        return new CheckpointEventDto(value.getId(), value.getJourneyId(), value.getCheckpointId(),
                value.getActorAccountId(), value.getEventType(), value.getSource(), value.getOccurredAt());
    }
}
