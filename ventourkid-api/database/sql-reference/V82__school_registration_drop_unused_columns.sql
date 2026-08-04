-- Soft-onboard cleanup: drop unused admin-approval / proof / revision columns
-- from school_representative_registration_requests.
-- Apply manually when ddl-auto: none.

-- Remap obsolete statuses before tightening the check constraint.
UPDATE public.school_representative_registration_requests
SET status = 'APPROVED',
    updated_at = now()
WHERE status IN (
    'PENDING_ADMIN_APPROVAL',
    'REVISION_REQUIRED',
    'FINAL_REJECTED',
    'CANCELLED',
    'EXPIRED'
);

ALTER TABLE public.school_representative_registration_requests
    DROP CONSTRAINT IF EXISTS school_representative_registration_requests_status_check;

ALTER TABLE public.school_representative_registration_requests
    ADD CONSTRAINT school_representative_registration_requests_status_check
    CHECK (status::text = ANY (ARRAY[
        'PENDING_PHONE_VERIFICATION'::text,
        'APPROVED'::text
    ]));

-- Unique + FKs that block dropping proof/candidate columns (names from historical dumps).
ALTER TABLE public.school_representative_registration_requests
    DROP CONSTRAINT IF EXISTS uks4hqcgxl52cijeix8yo9cdgkj;

ALTER TABLE public.school_representative_registration_requests
    DROP CONSTRAINT IF EXISTS fki67uv4yeysrpec4cgbjbnya0m;

ALTER TABLE public.school_representative_registration_requests
    DROP CONSTRAINT IF EXISTS fkdc1f8442gnspgiibwk5nt57gi;

-- Drop any remaining FKs on columns being removed (defensive for renamed constraints).
DO $$
DECLARE
    r record;
BEGIN
    FOR r IN
        SELECT c.conname
        FROM pg_constraint c
        JOIN pg_attribute a
          ON a.attrelid = c.conrelid
         AND a.attnum = ANY (c.conkey)
        WHERE c.conrelid = 'public.school_representative_registration_requests'::regclass
          AND c.contype = 'f'
          AND a.attname IN ('proof_document_id', 'candidate_school_id')
    LOOP
        EXECUTE format(
            'ALTER TABLE public.school_representative_registration_requests DROP CONSTRAINT IF EXISTS %I',
            r.conname
        );
    END LOOP;
END $$;

ALTER TABLE public.school_representative_registration_requests
    DROP COLUMN IF EXISTS proof_document_id,
    DROP COLUMN IF EXISTS candidate_school_id,
    DROP COLUMN IF EXISTS reviewed_by_account_id,
    DROP COLUMN IF EXISTS reviewed_at,
    DROP COLUMN IF EXISTS revision_reason,
    DROP COLUMN IF EXISTS final_rejection_reason,
    DROP COLUMN IF EXISTS revision_count,
    DROP COLUMN IF EXISTS last_revision_requested_at,
    DROP COLUMN IF EXISTS last_revision_email_sent_at,
    DROP COLUMN IF EXISTS last_resubmitted_at,
    DROP COLUMN IF EXISTS existing_school_selected,
    DROP COLUMN IF EXISTS duplicate_review_required;
