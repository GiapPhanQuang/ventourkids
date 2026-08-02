-- Consent package is plan-level JSONB; no extra package table is needed.
ALTER TABLE public.operation_plans
    ADD COLUMN IF NOT EXISTS parent_consent_package jsonb NOT NULL DEFAULT '{}'::jsonb;

-- Proof is immutable with each existing scope-level authorization record.
ALTER TABLE public.authorization_records
    ADD COLUMN IF NOT EXISTS consent_proof jsonb NOT NULL DEFAULT '{}'::jsonb;

ALTER TABLE public.authorization_records
    DROP CONSTRAINT IF EXISTS authorization_records_scope_chk;
ALTER TABLE public.authorization_records
    ADD CONSTRAINT authorization_records_scope_chk CHECK (scope IN (
        'FACE_ATTENDANCE', 'MEDIA_VISIBILITY', 'LIVESTREAM_ACCESS',
        'INDIVIDUAL_TRACKER', 'VEHICLE_GPS_TRACKING'
    ));

-- Runtime-configurable public origin for links sent to parents.
INSERT INTO public.system_policies (
    id, category, code, name, description, value_text, value_jsonb, created_at, updated_at
)
VALUES (
    '50000000-0000-4000-8000-000000000001',
    'CONSENT',
    'CONSENT_PUBLIC_BASE_URL',
    'Consent public web origin',
    'Public web origin used in consent links sent to parents.',
    'https://app.ventourkids.vn',
    to_jsonb('https://app.ventourkids.vn'::text),
    NOW(),
    NOW()
)
ON CONFLICT (code) DO NOTHING;

COMMENT ON COLUMN public.operation_plans.parent_consent_package IS
    'Versioned notice snapshot, scope definitions and deadline for parent consent.';
COMMENT ON COLUMN public.authorization_records.consent_proof IS
    'Immutable delivery/OTP/version/snapshot evidence for this parent-confirmed scope.';
