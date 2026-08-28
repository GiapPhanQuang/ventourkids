-- Phone-GPS alerts only. Apply manually (ddl-auto=none).
-- Also applied at boot by TrackingAlertSchemaCompatibilityRunner.

DELETE FROM tracking_alerts
WHERE alert_type NOT IN ('LOW_BATTERY', 'GPS_SIGNAL_LOST', 'GPS_GAP_OVERRIDE');

ALTER TABLE tracking_alerts
    DROP CONSTRAINT IF EXISTS ck_tracking_alert_type;

ALTER TABLE tracking_alerts
    ADD CONSTRAINT ck_tracking_alert_type
    CHECK (alert_type IN (
        'LOW_BATTERY', 'GPS_SIGNAL_LOST', 'GPS_GAP_OVERRIDE'
    ));
