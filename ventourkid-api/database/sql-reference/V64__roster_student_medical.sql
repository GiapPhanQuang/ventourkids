-- Structured per-student medical / food allergy (G17 support).
-- Apply manually when ddl-auto: none.

CREATE TABLE IF NOT EXISTS public.roster_student_medical (
    roster_student_id uuid PRIMARY KEY
        REFERENCES public.booking_roster_students (id) ON DELETE CASCADE,
    has_medical_condition boolean NOT NULL DEFAULT false,
    severity varchar(16) NOT NULL DEFAULT 'NONE',
    food_allergies_encrypted varchar(1000) NULL,
    other_allergies_encrypted varchar(1000) NULL,
    chronic_conditions_encrypted varchar(1000) NULL,
    medications_encrypted varchar(1000) NULL,
    dietary_restrictions_encrypted varchar(1000) NULL,
    emergency_note_encrypted varchar(1000) NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    updated_by uuid NULL,
    CONSTRAINT roster_student_medical_severity_chk CHECK (
        severity IN ('NONE', 'LOW', 'MEDIUM', 'CRITICAL')
    )
);

CREATE INDEX IF NOT EXISTS idx_roster_student_medical_severity
    ON public.roster_student_medical (severity)
    WHERE severity <> 'NONE';

COMMENT ON TABLE public.roster_student_medical IS
    '1:1 medical profile for roster student; AES fields mirror roster PII pattern; G17 CRITICAL food allergy';
