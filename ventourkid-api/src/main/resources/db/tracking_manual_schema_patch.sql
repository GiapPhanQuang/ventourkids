-- ============================================================
-- TRACKING MANUAL SCHEMA PATCH
-- Run manually on Supabase/PostgreSQL after restoring supabase_backup.sql.
-- This is NOT a Flyway migration.
-- ============================================================

-- Part 1: production ingestion support table.
CREATE TABLE IF NOT EXISTS telemetry_ingestion_logs (
  id UUID PRIMARY KEY,
  device_code VARCHAR(80),
  ingestion_source VARCHAR(10) NOT NULL,
  topic VARCHAR(255),
  payload_json JSONB,
  payload_hash VARCHAR(96) NOT NULL,
  signature_hash VARCHAR(96),
  nonce_hash VARCHAR(96),
  validation_status VARCHAR(20) NOT NULL,
  failure_code VARCHAR(80),
  failure_message VARCHAR(500),
  telemetry_event_id UUID REFERENCES telemetry_events(id),
  ip_address VARCHAR(64),
  user_agent VARCHAR(512),
  received_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT ck_telemetry_ingestion_logs_source CHECK (ingestion_source IN ('REST', 'MQTT')),
  CONSTRAINT ck_telemetry_ingestion_logs_status CHECK (validation_status IN ('ACCEPTED', 'REJECTED'))
);

-- Part 2: sensitive tracking access audit.
CREATE TABLE IF NOT EXISTS tracking_audit_events (
  id UUID PRIMARY KEY,
  actor_account_id UUID,
  actor_role VARCHAR(100),
  operation_plan_id UUID,
  target_type VARCHAR(30),
  target_id UUID,
  assignment_id UUID,
  action VARCHAR(80) NOT NULL,
  reason VARCHAR(500),
  result VARCHAR(30) NOT NULL,
  request_id VARCHAR(120),
  created_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT ck_tracking_audit_action CHECK (action IN (
    'VIEW_LOCATION',
    'VIEW_SELECTED_STUDENT_LAST_KNOWN',
    'VIEW_SELECTED_STUDENT_TRAIL',
    'VIEW_RAW_TELEMETRY',
    'VIEW_INCIDENT_TRACE'
  )),
  CONSTRAINT ck_tracking_audit_result CHECK (result IN ('ALLOWED', 'DENIED'))
);

-- Production constraints/indexes expected by Part 1 + Part 2.
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'fk_tracker_assignments_operation_plan'
  ) THEN
    ALTER TABLE tracker_assignments
      ADD CONSTRAINT fk_tracker_assignments_operation_plan
      FOREIGN KEY (operation_plan_id) REFERENCES operation_plans(id);
  END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_tracker_assignments_active_device
  ON tracker_assignments(device_id)
  WHERE active = true;

CREATE UNIQUE INDEX IF NOT EXISTS uq_telemetry_device_nonce
  ON telemetry_events(device_id, nonce_hash);

CREATE UNIQUE INDEX IF NOT EXISTS uq_telemetry_device_event
  ON telemetry_events(device_id, event_id)
  WHERE event_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_telemetry_device_recorded_sequence
  ON telemetry_events(device_id, recorded_at, sequence_no)
  WHERE sequence_no IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_tracker_assignments_plan_active
  ON tracker_assignments(operation_plan_id, active);

CREATE INDEX IF NOT EXISTS idx_tracker_assignments_target_plan_active
  ON tracker_assignments(target_type, target_id, operation_plan_id, active);

CREATE INDEX IF NOT EXISTS idx_telemetry_assignment_recorded_at
  ON telemetry_events(assignment_id, recorded_at DESC);

CREATE INDEX IF NOT EXISTS idx_telemetry_device_recorded_at
  ON telemetry_events(device_id, recorded_at DESC);

CREATE INDEX IF NOT EXISTS idx_tracking_audit_actor_time
  ON tracking_audit_events(actor_account_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_tracking_audit_assignment_time
  ON tracking_audit_events(assignment_id, created_at DESC);
