-- Simplify roster storage so student PII is scoped to a booking instead of
-- being stored as long-lived student/class master data.
--
-- This migration intentionally removes the previous master-data model:
--   students
--   school_classes
--   student_class_memberships
--
-- New model:
--   roster_import_batches      one uploaded roster file for one booking
--   booking_roster_students    encrypted roster rows scoped to one booking
--   roster_audit_events        PII-safe audit trail for import/anonymization

DROP TABLE IF EXISTS public.booking_roster_students CASCADE;
DROP TABLE IF EXISTS public.roster_audit_events CASCADE;
DROP TABLE IF EXISTS public.roster_import_batches CASCADE;

DROP TABLE IF EXISTS public.student_class_memberships CASCADE;
DROP TABLE IF EXISTS public.school_classes CASCADE;
DROP TABLE IF EXISTS public.students CASCADE;

CREATE TABLE public.roster_import_batches (
    id uuid PRIMARY KEY,
    booking_id uuid NOT NULL,
    school_id uuid NOT NULL,
    uploaded_by_account_id uuid,
    file_name varchar(255) NOT NULL,
    file_hash varchar(128) NOT NULL,
    status varchar(32) NOT NULL,
    total_rows integer DEFAULT 0 NOT NULL,
    success_rows integer DEFAULT 0 NOT NULL,
    failed_rows integer DEFAULT 0 NOT NULL,
    failure_code varchar(80),
    retention_expires_at timestamptz NOT NULL,
    anonymized_at timestamptz,
    started_at timestamptz DEFAULT now() NOT NULL,
    completed_at timestamptz,
    CONSTRAINT chk_roster_import_batches_status
        CHECK (status IN ('STARTED', 'SUCCESS', 'PARTIAL_SUCCESS', 'FAILED', 'REJECTED', 'ANONYMIZED'))
);

CREATE TABLE public.booking_roster_students (
    id uuid PRIMARY KEY,
    booking_id uuid NOT NULL,
    school_id uuid NOT NULL,
    import_batch_id uuid NOT NULL,
    row_number integer NOT NULL,

    -- Student PII. Store encrypted values only where practical, and keep
    -- masked/hash fields for display, dedupe, and support without exposing PII.
    full_name_encrypted varchar(512) NOT NULL,
    full_name_masked varchar(160),
    date_of_birth_encrypted varchar(255),
    gender varchar(20),
    student_code_hash varchar(128),
    roster_identity_hash varchar(128) NOT NULL,

    class_name varchar(80) NOT NULL,
    normalized_class_name varchar(80) NOT NULL,

    parent_name_encrypted varchar(512),
    parent_phone_encrypted varchar(255),
    parent_phone_masked varchar(32),
    notes_encrypted varchar(1000),

    roster_status varchar(32) DEFAULT 'ACTIVE' NOT NULL,
    retention_expires_at timestamptz NOT NULL,
    anonymized_at timestamptz,
    created_at timestamptz DEFAULT now() NOT NULL,
    updated_at timestamptz DEFAULT now() NOT NULL,

    CONSTRAINT chk_booking_roster_students_status
        CHECK (roster_status IN ('ACTIVE', 'ANONYMIZED', 'DELETED'))
);

CREATE TABLE public.roster_audit_events (
    id uuid PRIMARY KEY,
    batch_id uuid,
    booking_id uuid NOT NULL,
    school_id uuid NOT NULL,
    actor_account_id uuid,
    action varchar(64) NOT NULL,
    status varchar(32) NOT NULL,
    total_rows integer DEFAULT 0 NOT NULL,
    success_rows integer DEFAULT 0 NOT NULL,
    failed_rows integer DEFAULT 0 NOT NULL,
    reason_code varchar(80),
    metadata text DEFAULT '{}' NOT NULL,
    created_at timestamptz DEFAULT now() NOT NULL,

    CONSTRAINT chk_roster_audit_events_action
        CHECK (action IN ('IMPORT_STARTED', 'IMPORT_COMPLETED', 'IMPORT_FAILED', 'IMPORT_DENIED', 'ROSTER_ANONYMIZED', 'ROSTER_DELETED'))
);

ALTER TABLE public.roster_import_batches
    ADD CONSTRAINT fk_roster_import_batches_booking
    FOREIGN KEY (booking_id) REFERENCES public.bookings(id);

ALTER TABLE public.roster_import_batches
    ADD CONSTRAINT fk_roster_import_batches_school
    FOREIGN KEY (school_id) REFERENCES public.schools(id);

ALTER TABLE public.roster_import_batches
    ADD CONSTRAINT fk_roster_import_batches_uploaded_by
    FOREIGN KEY (uploaded_by_account_id) REFERENCES public.accounts(id) ON DELETE SET NULL;

ALTER TABLE public.booking_roster_students
    ADD CONSTRAINT fk_booking_roster_students_booking
    FOREIGN KEY (booking_id) REFERENCES public.bookings(id);

ALTER TABLE public.booking_roster_students
    ADD CONSTRAINT fk_booking_roster_students_school
    FOREIGN KEY (school_id) REFERENCES public.schools(id);

ALTER TABLE public.booking_roster_students
    ADD CONSTRAINT fk_booking_roster_students_import_batch
    FOREIGN KEY (import_batch_id) REFERENCES public.roster_import_batches(id);

ALTER TABLE public.roster_audit_events
    ADD CONSTRAINT fk_roster_audit_events_batch
    FOREIGN KEY (batch_id) REFERENCES public.roster_import_batches(id) ON DELETE SET NULL;

ALTER TABLE public.roster_audit_events
    ADD CONSTRAINT fk_roster_audit_events_booking
    FOREIGN KEY (booking_id) REFERENCES public.bookings(id);

ALTER TABLE public.roster_audit_events
    ADD CONSTRAINT fk_roster_audit_events_school
    FOREIGN KEY (school_id) REFERENCES public.schools(id);

ALTER TABLE public.roster_audit_events
    ADD CONSTRAINT fk_roster_audit_events_actor
    FOREIGN KEY (actor_account_id) REFERENCES public.accounts(id) ON DELETE SET NULL;

CREATE UNIQUE INDEX uk_roster_import_file
    ON public.roster_import_batches (booking_id, school_id, file_hash);

CREATE UNIQUE INDEX uk_booking_roster_identity
    ON public.booking_roster_students (booking_id, roster_identity_hash)
    WHERE roster_status = 'ACTIVE';

CREATE UNIQUE INDEX uk_booking_roster_student_code
    ON public.booking_roster_students (booking_id, student_code_hash)
    WHERE student_code_hash IS NOT NULL AND roster_status = 'ACTIVE';

CREATE INDEX idx_roster_batches_booking_school
    ON public.roster_import_batches (booking_id, school_id);

CREATE INDEX idx_roster_batches_retention
    ON public.roster_import_batches (retention_expires_at)
    WHERE anonymized_at IS NULL;

CREATE INDEX idx_booking_roster_booking_class
    ON public.booking_roster_students (booking_id, normalized_class_name);

CREATE INDEX idx_booking_roster_school
    ON public.booking_roster_students (school_id);

CREATE INDEX idx_booking_roster_retention
    ON public.booking_roster_students (retention_expires_at)
    WHERE anonymized_at IS NULL;

CREATE INDEX idx_roster_audit_booking
    ON public.roster_audit_events (booking_id, created_at DESC);

CREATE INDEX idx_roster_audit_batch
    ON public.roster_audit_events (batch_id);
