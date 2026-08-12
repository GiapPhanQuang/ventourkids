-- Wave C / BR-23–29: school-managed authorization records (4 scopes).
-- Apply manually when ddl-auto: none.

CREATE TABLE IF NOT EXISTS public.authorization_records (
    id uuid PRIMARY KEY,
    operation_plan_id uuid NOT NULL REFERENCES public.operation_plans (id) ON DELETE CASCADE,
    roster_student_id uuid NOT NULL REFERENCES public.booking_roster_students (id) ON DELETE CASCADE,
    scope varchar(40) NOT NULL,
    authorized boolean NOT NULL,
    confirmation_channel varchar(32) NOT NULL,
    confirmation_note text NULL,
    reason text NULL,
    evidence_document_id uuid NULL,
    confirmed_by uuid NOT NULL,
    confirmed_at timestamptz NOT NULL DEFAULT now(),
    superseded_at timestamptz NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT authorization_records_scope_chk CHECK (
        scope IN (
            'FACE_ATTENDANCE',
            'MEDIA_VISIBILITY',
            'LIVESTREAM_ACCESS',
            'INDIVIDUAL_TRACKER'
        )
    ),
    CONSTRAINT authorization_records_channel_chk CHECK (
        confirmation_channel IN ('SCHOOL_ONLINE', 'PHONE_PROXY', 'PARENT_ONLINE')
    )
);

CREATE INDEX IF NOT EXISTS idx_auth_records_plan_student
    ON public.authorization_records (operation_plan_id, roster_student_id, scope, confirmed_at DESC);

CREATE INDEX IF NOT EXISTS idx_auth_records_active
    ON public.authorization_records (operation_plan_id, roster_student_id, scope)
    WHERE superseded_at IS NULL;

COMMENT ON TABLE public.authorization_records IS
    'BR-23/24/29 school-managed paper authorization per student×tour×scope; immutable append-only';
COMMENT ON COLUMN public.authorization_records.confirmation_channel IS
    'SCHOOL_ONLINE (School Rep web) | PHONE_PROXY (Ops/Sale for OFFLINE schools) | PARENT_ONLINE (parent mobile app)';
COMMENT ON COLUMN public.authorization_records.superseded_at IS
    'Set when a newer record for same plan+student+scope is created (BR-29)';
