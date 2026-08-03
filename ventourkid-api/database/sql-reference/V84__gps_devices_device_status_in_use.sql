-- Registry assignment lifecycle uses IN_USE when a live tracker_assignments row is active.
-- V71 only allowed AVAILABLE/MAINTENANCE/LOST/RETIRED; lock→READY then fails on markInUseForAssignment.
ALTER TABLE gps_devices DROP CONSTRAINT IF EXISTS gps_devices_device_status_check;
ALTER TABLE gps_devices ADD CONSTRAINT gps_devices_device_status_check
    CHECK (device_status IN ('AVAILABLE', 'IN_USE', 'MAINTENANCE', 'LOST', 'RETIRED'));
