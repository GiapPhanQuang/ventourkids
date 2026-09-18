-- Manual fallback for when vehicle GPS/geofence cannot establish an arrival.
-- Apply manually to every deployed database (Hibernate ddl-auto is disabled).

ALTER TABLE operation_checkpoint_events
    ADD COLUMN IF NOT EXISTS manual_reason text;

ALTER TABLE operation_checkpoint_events
    DROP CONSTRAINT IF EXISTS ck_checkpoint_event_source;

ALTER TABLE operation_checkpoint_events
    ADD CONSTRAINT ck_checkpoint_event_source
    CHECK (source IN ('GUIDE', 'GUIDE_MANUAL', 'GEOFENCE', 'SYSTEM'));

ALTER TABLE operation_checkpoint_events
    ADD CONSTRAINT ck_checkpoint_event_manual_reason
    CHECK (
        (source <> 'GUIDE_MANUAL')
        OR (manual_reason IS NOT NULL AND btrim(manual_reason) <> '')
    );
