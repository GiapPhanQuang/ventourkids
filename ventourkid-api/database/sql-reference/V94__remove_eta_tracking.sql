-- ETA is no longer a product feature. Remove its persisted cache and historical alerts.
-- Apply manually before deploying the API because Hibernate schema generation is disabled.

DELETE FROM tracking_alerts WHERE alert_type = 'ETA_DELAY';

ALTER TABLE tracker_assignments
    DROP COLUMN IF EXISTS eta_by_checkpoint;

ALTER TABLE tracking_alerts
    DROP CONSTRAINT IF EXISTS ck_tracking_alert_type;

ALTER TABLE tracking_alerts
    ADD CONSTRAINT ck_tracking_alert_type
    CHECK (alert_type IN (
        'OFFLINE', 'LOW_BATTERY', 'GEOFENCE_ENTER', 'GEOFENCE_EXIT',
        'STUDENT_SEPARATION', 'STOP_TOO_LONG', 'SPEEDING', 'SOS',
        'ARRIVED', 'DEPARTED', 'DEVICE_REPLACED'
    ));
