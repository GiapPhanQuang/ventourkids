-- Unused: never read by snapshot/UI; ingest did not populate quality_flags;
-- heading/altitude were optional and unused by geofence or alerts.

ALTER TABLE telemetry_events
    DROP CONSTRAINT IF EXISTS ck_telemetry_measurements;

ALTER TABLE telemetry_events
    DROP COLUMN IF EXISTS heading_degrees,
    DROP COLUMN IF EXISTS altitude_meters,
    DROP COLUMN IF EXISTS quality_flags;
