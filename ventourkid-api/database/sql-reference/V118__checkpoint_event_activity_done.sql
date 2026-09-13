-- Guide can mark catalog activity done at a destination stop (not ARRIVAL/DEPARTURE).
-- Also applied at boot by CheckpointEventSchemaCompatibilityRunner.

ALTER TABLE operation_checkpoint_events
    DROP CONSTRAINT IF EXISTS ck_checkpoint_event_type;

ALTER TABLE operation_checkpoint_events
    ADD CONSTRAINT ck_checkpoint_event_type
    CHECK (event_type IN ('ARRIVAL', 'DEPARTURE', 'ACTIVITY_DONE'));
