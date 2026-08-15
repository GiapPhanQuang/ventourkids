-- Developer mode feature flag (toggle from Admin Dev tools UI).
-- Safe to re-run.

INSERT INTO system_policies (
    id, code, name, category, value_text, value_jsonb, description, created_at, updated_at
) VALUES (
    gen_random_uuid(),
    'DEVELOPER_MODE',
    'Developer mode',
    'FEATURE',
    'false',
    '{"enabled": false}'::jsonb,
    'When enabled, admins with DATA_RETENTION_MANAGE may manually run post-tour retention and expiry jobs.',
    now(),
    now()
)
ON CONFLICT (code) DO NOTHING;
