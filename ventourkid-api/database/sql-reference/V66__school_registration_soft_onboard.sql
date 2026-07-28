-- School registration soft-onboard: optional proof doc + Map4D coordinates on schools.
-- Run manually when ddl-auto=none (project convention).

ALTER TABLE public.school_representative_registration_requests
    ALTER COLUMN proof_document_id DROP NOT NULL;

ALTER TABLE public.schools
    ADD COLUMN IF NOT EXISTS latitude DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS longitude DOUBLE PRECISION;
