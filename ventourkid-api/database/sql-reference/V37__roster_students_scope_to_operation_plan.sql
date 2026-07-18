-- Scope roster source rows directly to operation plans.
--
-- Previous model:
--   booking_roster_students.booking_id
--   operation_plan_students(operation_plan_id, roster_student_id)
--
-- New model:
--   booking_roster_students.operation_plan_id
--   booking is derived through operation_plans.booking_id

ALTER TABLE public.booking_roster_students
    ADD COLUMN IF NOT EXISTS operation_plan_id uuid;

UPDATE public.booking_roster_students brs
SET operation_plan_id = op.id
FROM public.operation_plans op
WHERE op.booking_id = brs.booking_id
  AND brs.operation_plan_id IS NULL;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM public.booking_roster_students
        WHERE operation_plan_id IS NULL
    ) THEN
        RAISE EXCEPTION 'Cannot migrate roster rows: some bookings do not have operation_plans';
    END IF;
END $$;

ALTER TABLE public.booking_roster_students
    ALTER COLUMN operation_plan_id SET NOT NULL;

ALTER TABLE public.booking_roster_students
    DROP CONSTRAINT IF EXISTS fk_booking_roster_students_booking;

ALTER TABLE public.booking_roster_students
    ADD CONSTRAINT fk_booking_roster_students_operation_plan
    FOREIGN KEY (operation_plan_id) REFERENCES public.operation_plans(id) ON DELETE CASCADE;

DROP INDEX IF EXISTS public.idx_booking_roster_booking_class;
DROP INDEX IF EXISTS public.idx_booking_roster_parent_phone_hash;
DROP INDEX IF EXISTS public.uk_booking_roster_identity;
DROP INDEX IF EXISTS public.uk_booking_roster_student_code;
DROP INDEX IF EXISTS public.uq_booking_roster_student_compat;

CREATE INDEX IF NOT EXISTS idx_booking_roster_operation_plan_class
    ON public.booking_roster_students (operation_plan_id, normalized_class_name);

CREATE INDEX IF NOT EXISTS idx_booking_roster_operation_plan_parent_phone_hash
    ON public.booking_roster_students (operation_plan_id, parent_phone_hash)
    WHERE roster_status = 'ACTIVE';

CREATE UNIQUE INDEX IF NOT EXISTS uk_booking_roster_operation_plan_identity
    ON public.booking_roster_students (operation_plan_id, roster_identity_hash)
    WHERE roster_status = 'ACTIVE';

CREATE UNIQUE INDEX IF NOT EXISTS uk_booking_roster_operation_plan_student_code
    ON public.booking_roster_students (operation_plan_id, student_code_hash)
    WHERE student_code_hash IS NOT NULL AND roster_status = 'ACTIVE';

CREATE UNIQUE INDEX IF NOT EXISTS uq_booking_roster_operation_plan_student_compat
    ON public.booking_roster_students (operation_plan_id, student_id)
    WHERE student_id IS NOT NULL;

ALTER TABLE public.booking_roster_students
    DROP COLUMN IF EXISTS booking_id;

DROP TABLE IF EXISTS public.operation_plan_students CASCADE;
