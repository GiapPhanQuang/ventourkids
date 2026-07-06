-- Add FK from tracker_assignments.operation_plan_id to operation_plans.id.
DO $$
DECLARE
  orphan_count integer;
BEGIN
  SELECT COUNT(*) INTO orphan_count
  FROM tracker_assignments ta
  WHERE ta.operation_plan_id IS NOT NULL
    AND NOT EXISTS (
      SELECT 1
      FROM operation_plans op
      WHERE op.id = ta.operation_plan_id
    );

  IF orphan_count > 0 THEN
    RAISE EXCEPTION
      'Cannot add fk_tracker_assignments_operation_plan: % tracker_assignments rows reference missing operation_plans. Clean these rows manually before migrating.',
      orphan_count;
  END IF;
END $$;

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

-- Add active-device unique partial index.
CREATE UNIQUE INDEX IF NOT EXISTS uq_tracker_assignments_active_device
  ON tracker_assignments(device_id)
  WHERE active = true;

-- Add telemetry replay/duplicate unique indexes.
CREATE UNIQUE INDEX IF NOT EXISTS uq_telemetry_device_nonce
  ON telemetry_events(device_id, nonce_hash);

CREATE UNIQUE INDEX IF NOT EXISTS uq_telemetry_device_event
  ON telemetry_events(device_id, event_id)
  WHERE event_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_telemetry_device_recorded_sequence
  ON telemetry_events(device_id, recorded_at, sequence_no)
  WHERE sequence_no IS NOT NULL;

-- Add query indexes.
CREATE INDEX IF NOT EXISTS idx_tracker_assignments_plan_active
  ON tracker_assignments(operation_plan_id, active);

CREATE INDEX IF NOT EXISTS idx_tracker_assignments_target_plan_active
  ON tracker_assignments(target_type, target_id, operation_plan_id, active);

CREATE INDEX IF NOT EXISTS idx_telemetry_assignment_recorded_at
  ON telemetry_events(assignment_id, recorded_at DESC);

CREATE INDEX IF NOT EXISTS idx_telemetry_device_recorded_at
  ON telemetry_events(device_id, recorded_at DESC);

-- Add telemetry_ingestion_logs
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
