-- Indexes for geofence-driven checkpoint arrival events (idempotency + progress reads).

CREATE UNIQUE INDEX IF NOT EXISTS uq_oce_idempotency_key
    ON operation_checkpoint_events (idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_oce_journey_checkpoint_type
    ON operation_checkpoint_events (journey_id, checkpoint_id, event_type);
