package com.ventourkids.features.tracking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "operation_checkpoint_events")
public class OperationCheckpointEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID journeyId;
    private UUID checkpointId;
    private UUID telemetryEventId;
    private UUID actorAccountId;
    private String eventType;
    private String source;
    private String idempotencyKey;
    private Instant occurredAt;
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        createdAt = createdAt == null ? Instant.now() : createdAt;
        occurredAt = occurredAt == null ? Instant.now() : occurredAt;
    }

    public UUID getId() { return id; }
    public UUID getJourneyId() { return journeyId; }
    public void setJourneyId(UUID value) { journeyId = value; }
    public UUID getCheckpointId() { return checkpointId; }
    public void setCheckpointId(UUID value) { checkpointId = value; }
    public UUID getTelemetryEventId() { return telemetryEventId; }
    public void setTelemetryEventId(UUID value) { telemetryEventId = value; }
    public UUID getActorAccountId() { return actorAccountId; }
    public void setActorAccountId(UUID value) { actorAccountId = value; }
    public String getEventType() { return eventType; }
    public void setEventType(String value) { eventType = value; }
    public String getSource() { return source; }
    public void setSource(String value) { source = value; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String value) { idempotencyKey = value; }
    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant value) { occurredAt = value; }
}
