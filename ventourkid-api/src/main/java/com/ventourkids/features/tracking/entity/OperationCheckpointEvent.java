package com.ventourkids.features.tracking.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "operation_checkpoint_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OperationCheckpointEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "journey_id", nullable = false)
    private UUID journeyId;

    @Column(name = "checkpoint_id", nullable = false)
    private UUID checkpointId;

    @Column(name = "telemetry_event_id")
    private UUID telemetryEventId;

    @Column(name = "actor_account_id")
    private UUID actorAccountId;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType; // ARRIVAL, DEPARTURE, ACTIVITY_DONE

    @Column(name = "source", nullable = false, length = 20)
    private String source; // GUIDE, GUIDE_MANUAL, GEOFENCE, SYSTEM (incl. same-destination inherit)

    /** Mandatory only for source=GUIDE_MANUAL; never represents a GPS observation. */
    @Column(name = "manual_reason", length = 500)
    private String manualReason;

    @Column(name = "idempotency_key", length = 120)
    private String idempotencyKey;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (occurredAt == null) occurredAt = Instant.now();
    }
}
