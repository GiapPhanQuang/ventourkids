-- Post-tour data retention (BF-04 / BR-68 / Luật BVDLCN 91/2025).
-- Safe to re-run (IF NOT EXISTS / ON CONFLICT).
-- Retention jobs query operation_plans (COMPLETED + updated_at) + system_policies;
-- no separate schedule table.

-- Drop orphan schedule table if an earlier draft created it.
DROP TABLE IF EXISTS data_retention_schedules;

-- Tour media linked to an incident must not be purged by MEDIA retention (BR-58 / INCIDENT policy).
ALTER TABLE tour_media
    ADD COLUMN IF NOT EXISTS incident_id UUID;

CREATE INDEX IF NOT EXISTS idx_tour_media_incident_id
    ON tour_media (incident_id)
    WHERE incident_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- RETENTION system_policies defaults (admin CRUD already reads category=RETENTION)
-- ---------------------------------------------------------------------------
INSERT INTO system_policies (
    id, category, code, name, description, value_text, value_jsonb, created_at, updated_at
) VALUES
(
    'a8700000-0000-4000-8000-000000000001',
    'RETENTION',
    'FACE_ENROLLMENT',
    'Face enrollment biometrics',
    'Hard-delete face embeddings and enrollment images within 24h after tour COMPLETED (Luật BVDLCN 91/2025).',
    '1',
    jsonb_build_object('retentionDays', 1, 'graceHours', 24, 'expirationAction', 'HARD_DELETE'),
    now(), now()
),
(
    'a8700000-0000-4000-8000-000000000002',
    'RETENTION',
    'MEDIA',
    'Tour media with face recognition',
    'Hard-delete approved tour media 30 days after tour COMPLETED. Incident-linked media is excluded.',
    '30',
    jsonb_build_object('retentionDays', 30, 'expirationAction', 'HARD_DELETE'),
    now(), now()
),
(
    'a8700000-0000-4000-8000-000000000003',
    'RETENTION',
    'LOCATION_TELEMETRY',
    'Location telemetry events',
    'Hard-delete GPS/telemetry events 30 days after tour COMPLETED.',
    '30',
    jsonb_build_object('retentionDays', 30, 'expirationAction', 'HARD_DELETE'),
    now(), now()
),
(
    'a8700000-0000-4000-8000-000000000004',
    'RETENTION',
    'LIVESTREAM_RECORDINGS',
    'Livestream recordings',
    'Hard-delete livestream S3 recordings 30 days after tour COMPLETED (or recordingRetentionExpiresAt).',
    '30',
    jsonb_build_object('retentionDays', 30, 'expirationAction', 'HARD_DELETE'),
    now(), now()
),
(
    'a8700000-0000-4000-8000-000000000005',
    'RETENTION',
    'TOUR_HISTORY',
    'Tour operation history',
    'Archive tour history for 5 years. Audit logs remain immutable (BR-66).',
    '1825',
    jsonb_build_object('retentionDays', 1825, 'expirationAction', 'ARCHIVE'),
    now(), now()
),
(
    'a8700000-0000-4000-8000-000000000006',
    'RETENTION',
    'INCIDENT_RECORDS',
    'Incident records and evidence',
    'Archive incident records for 3 years. Never purged by MEDIA retention.',
    '1095',
    jsonb_build_object('retentionDays', 1095, 'expirationAction', 'ARCHIVE'),
    now(), now()
)
ON CONFLICT (code) DO UPDATE SET
    category = EXCLUDED.category,
    name = EXCLUDED.name,
    description = EXCLUDED.description,
    value_text = COALESCE(system_policies.value_text, EXCLUDED.value_text),
    value_jsonb = COALESCE(system_policies.value_jsonb, EXCLUDED.value_jsonb),
    updated_at = now();
