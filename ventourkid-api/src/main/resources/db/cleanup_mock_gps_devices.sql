-- Cleanup mock GPS devices and all directly related tracking data.
--
-- Targets only seed/mock device codes that start with GPS-TEST.
-- It intentionally does not delete VTK-GPS-* devices created during manual testing.
--
-- Usage:
--   psql "$POSTGRES_URL" -f cleanup_mock_gps_devices.sql
--
-- To delete a different mock naming pattern, change the device_code LIKE predicate
-- in the tmp_mock_gps_devices temp table below.

BEGIN;

DROP TABLE IF EXISTS tmp_mock_gps_devices;
DROP TABLE IF EXISTS tmp_mock_tracker_assignments;
DROP TABLE IF EXISTS tmp_mock_telemetry_events;

CREATE TEMP TABLE tmp_mock_gps_devices ON COMMIT DROP AS
SELECT id, device_code
FROM public.gps_devices
WHERE device_code LIKE 'GPS-TEST%';

CREATE TEMP TABLE tmp_mock_tracker_assignments ON COMMIT DROP AS
SELECT ta.id
FROM public.tracker_assignments ta
JOIN tmp_mock_gps_devices md ON md.id = ta.device_id;

CREATE TEMP TABLE tmp_mock_telemetry_events ON COMMIT DROP AS
SELECT te.id
FROM public.telemetry_events te
JOIN tmp_mock_gps_devices md ON md.id = te.device_id;

-- Preview rows that will be affected before the destructive statements run.
SELECT 'gps_devices' AS table_name, COUNT(*) AS rows_to_delete FROM tmp_mock_gps_devices
UNION ALL
SELECT 'gps_device_credentials', COUNT(*)
FROM public.gps_device_credentials gdc
JOIN tmp_mock_gps_devices md ON md.id = gdc.device_id
UNION ALL
SELECT 'tracker_assignments', COUNT(*) FROM tmp_mock_tracker_assignments
UNION ALL
SELECT 'tracking_audit_events', COUNT(*)
FROM public.tracking_audit_events tae
JOIN tmp_mock_tracker_assignments ma ON ma.id = tae.assignment_id
UNION ALL
SELECT 'device_replacement_logs', COUNT(*)
FROM public.device_replacement_logs drl
JOIN tmp_mock_tracker_assignments ma ON ma.id = drl.old_assignment_id OR ma.id = drl.new_assignment_id
UNION ALL
SELECT 'telemetry_events', COUNT(*) FROM tmp_mock_telemetry_events
UNION ALL
SELECT 'telemetry_ingestion_logs', COUNT(*)
FROM public.telemetry_ingestion_logs til
WHERE til.telemetry_event_id IN (SELECT id FROM tmp_mock_telemetry_events)
   OR til.device_code IN (SELECT device_code FROM tmp_mock_gps_devices);

-- Delete in FK-safe order.
WITH deleted AS (
  DELETE FROM public.telemetry_ingestion_logs til
  WHERE til.telemetry_event_id IN (SELECT id FROM tmp_mock_telemetry_events)
     OR til.device_code IN (SELECT device_code FROM tmp_mock_gps_devices)
  RETURNING 1
)
SELECT 'telemetry_ingestion_logs' AS table_name, COUNT(*) AS deleted_rows FROM deleted;

WITH deleted AS (
  DELETE FROM public.tracking_audit_events tae
  WHERE tae.assignment_id IN (SELECT id FROM tmp_mock_tracker_assignments)
  RETURNING 1
)
SELECT 'tracking_audit_events' AS table_name, COUNT(*) AS deleted_rows FROM deleted;

WITH deleted AS (
  DELETE FROM public.device_replacement_logs drl
  WHERE drl.old_assignment_id IN (SELECT id FROM tmp_mock_tracker_assignments)
     OR drl.new_assignment_id IN (SELECT id FROM tmp_mock_tracker_assignments)
  RETURNING 1
)
SELECT 'device_replacement_logs' AS table_name, COUNT(*) AS deleted_rows FROM deleted;

WITH deleted AS (
  DELETE FROM public.telemetry_events te
  WHERE te.id IN (SELECT id FROM tmp_mock_telemetry_events)
  RETURNING 1
)
SELECT 'telemetry_events' AS table_name, COUNT(*) AS deleted_rows FROM deleted;

WITH deleted AS (
  DELETE FROM public.tracker_assignments ta
  WHERE ta.id IN (SELECT id FROM tmp_mock_tracker_assignments)
  RETURNING 1
)
SELECT 'tracker_assignments' AS table_name, COUNT(*) AS deleted_rows FROM deleted;

WITH deleted AS (
  DELETE FROM public.gps_device_credentials gdc
  WHERE gdc.device_id IN (SELECT id FROM tmp_mock_gps_devices)
  RETURNING 1
)
SELECT 'gps_device_credentials' AS table_name, COUNT(*) AS deleted_rows FROM deleted;

WITH deleted AS (
  DELETE FROM public.gps_devices gd
  WHERE gd.id IN (SELECT id FROM tmp_mock_gps_devices)
  RETURNING 1
)
SELECT 'gps_devices' AS table_name, COUNT(*) AS deleted_rows FROM deleted;

COMMIT;
