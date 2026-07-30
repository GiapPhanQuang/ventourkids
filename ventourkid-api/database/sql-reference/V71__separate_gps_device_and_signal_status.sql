ALTER TABLE gps_devices RENAME COLUMN tracker_state TO signal_status;
ALTER TABLE gps_devices RENAME CONSTRAINT gps_devices_tracker_state_check TO gps_devices_signal_status_check;
ALTER TABLE gps_devices DROP CONSTRAINT gps_devices_signal_status_check;
ALTER TABLE gps_devices ADD COLUMN device_status varchar(20) NOT NULL DEFAULT 'AVAILABLE';

UPDATE gps_devices
SET device_status = CASE signal_status
    WHEN 'REPLACED' THEN 'RETIRED'
    WHEN 'LAST_KNOWN' THEN 'LOST'
    ELSE 'AVAILABLE'
END,
signal_status = CASE
    WHEN signal_status = 'OFFLINE' THEN 'OFFLINE'
    WHEN signal_status = 'STALE' THEN 'STALE'
    WHEN signal_status IN ('ACTIVE', 'LOW_BATTERY') AND last_seen_at IS NOT NULL THEN 'ONLINE'
    ELSE 'UNKNOWN'
END;

ALTER TABLE gps_devices ADD CONSTRAINT gps_devices_signal_status_check
    CHECK (signal_status IN ('ONLINE', 'STALE', 'OFFLINE', 'UNKNOWN'));
ALTER TABLE gps_devices ADD CONSTRAINT gps_devices_device_status_check
    CHECK (device_status IN ('AVAILABLE', 'MAINTENANCE', 'LOST', 'RETIRED'));
