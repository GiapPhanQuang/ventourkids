-- Restore geofence enter/exit on tracking_alerts.
-- Also applied at boot by TrackingAlertSchemaCompatibilityRunner.

ALTER TABLE tracking_alerts
    DROP CONSTRAINT IF EXISTS ck_tracking_alert_type;

ALTER TABLE tracking_alerts
    ADD CONSTRAINT ck_tracking_alert_type
    CHECK (alert_type IN (
        'LOW_BATTERY', 'GPS_SIGNAL_LOST', 'GPS_GAP_OVERRIDE',
        'GEOFENCE_ENTER', 'GEOFENCE_EXIT'
    ));
