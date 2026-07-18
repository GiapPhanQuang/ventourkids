ALTER TABLE IF EXISTS public.attendance_records
    ADD COLUMN IF NOT EXISTS checkpoint_id UUID;

UPDATE public.attendance_records record_row
SET checkpoint_id = session_row.checkpoint_id
FROM public.attendance_sessions session_row
WHERE record_row.session_id = session_row.id
  AND record_row.checkpoint_id IS NULL
  AND session_row.checkpoint_id IS NOT NULL;

UPDATE public.attendance_records
SET checkpoint_id = '00000000-0000-4000-8000-000000000000'
WHERE checkpoint_id IS NULL;

ALTER TABLE IF EXISTS public.attendance_records
    ALTER COLUMN checkpoint_id SET NOT NULL;

ALTER TABLE IF EXISTS public.attendance_records
    DROP CONSTRAINT IF EXISTS uq_attendance_records_session_student,
    DROP CONSTRAINT IF EXISTS uq_attendance_records_session_roster_student,
    DROP CONSTRAINT IF EXISTS uq_attendance_records_session_checkpoint_student,
    DROP CONSTRAINT IF EXISTS uq_attendance_records_session_checkpoint_student_id,
    DROP CONSTRAINT IF EXISTS uq_attendance_records_session_checkpoint_roster_student,
    DROP CONSTRAINT IF EXISTS uq_attendance_records_session_checkpoint_roster_student_id;

DO $$
DECLARE
    student_column text;
BEGIN
    IF to_regclass('public.attendance_records') IS NULL THEN
        RETURN;
    END IF;

    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'attendance_records'
          AND column_name = 'roster_student_id'
    ) THEN
        student_column := 'roster_student_id';
    ELSE
        student_column := 'student_id';
    END IF;

    EXECUTE format(
        'ALTER TABLE public.attendance_records
         ADD CONSTRAINT uq_attendance_records_session_checkpoint_%1$s
         UNIQUE (session_id, checkpoint_id, %1$s)',
        student_column
    );
END $$;

CREATE INDEX IF NOT EXISTS idx_attendance_records_session_checkpoint_status
    ON public.attendance_records (session_id, checkpoint_id, final_status);

ALTER TABLE IF EXISTS public.attendance_audit_events
    ADD COLUMN IF NOT EXISTS checkpoint_id UUID;

UPDATE public.attendance_audit_events audit_row
SET checkpoint_id = session_row.checkpoint_id
FROM public.attendance_sessions session_row
WHERE audit_row.session_id = session_row.id
  AND audit_row.checkpoint_id IS NULL;

CREATE INDEX IF NOT EXISTS idx_attendance_audit_session_checkpoint_created
    ON public.attendance_audit_events (session_id, checkpoint_id, created_at DESC);
