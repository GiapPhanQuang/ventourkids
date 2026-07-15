-- Normalize face/media storage without adding a separate face profile table.
--
-- Canonical tables after this migration:
--   booking_roster_students  stores roster identity + face enrollment image
--   face_embedding           stores vectors and points directly to roster students
--   tour_media               stores uploaded tour media
--   media_face_matches       stores recognized faces in tour media

-- Remove unused legacy media branch.
DROP TABLE IF EXISTS public.media_student_match CASCADE;
DROP TABLE IF EXISTS public.media_face_detection CASCADE;
DROP TABLE IF EXISTS public.media_asset CASCADE;

-- Keep media_face_matches available for tour media face tagging/search.
CREATE TABLE IF NOT EXISTS public.media_face_matches (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    media_id uuid NOT NULL,
    student_id uuid,
    student_display_name varchar(255),
    confidence numeric(6,5) NOT NULL,
    bounding_box text,
    provider varchar(64) NOT NULL,
    provider_face_id varchar(255),
    match_status varchar(32) NOT NULL,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT ck_media_face_match_status CHECK (match_status IN ('MATCHED', 'UNKNOWN', 'LOW_CONFIDENCE')),
    CONSTRAINT ck_media_face_match_confidence CHECK (confidence >= 0 AND confidence <= 1),
    CONSTRAINT ck_media_face_match_student_required CHECK (match_status <> 'MATCHED' OR student_id IS NOT NULL)
);

-- Backfill latest accepted face sample image into roster before dropping face_sample.
DO $$
BEGIN
    IF to_regclass('public.face_profile') IS NOT NULL
       AND to_regclass('public.face_sample') IS NOT NULL THEN
        UPDATE public.booking_roster_students brs
        SET profile_image_url = COALESCE(brs.profile_image_url, latest.image_url),
            profile_image_uploaded_at = COALESCE(brs.profile_image_uploaded_at, latest.captured_at),
            updated_at = now()
        FROM (
            SELECT DISTINCT ON (fp.student_id, fp.school_id)
                   fp.student_id,
                   fp.school_id,
                   fs.image_url,
                   fs.captured_at
            FROM public.face_profile fp
            JOIN public.face_sample fs ON fs.face_profile_id = fp.id
            WHERE fs.is_accepted = true
              AND fs.image_url IS NOT NULL
            ORDER BY fp.student_id, fp.school_id, fs.captured_at DESC NULLS LAST, fs.id DESC
        ) latest
        WHERE brs.school_id = latest.school_id
          AND COALESCE(brs.student_id, brs.id) = latest.student_id
          AND brs.profile_image_url IS NULL;
    END IF;
END $$;

-- Convert face_embedding.face_profile_id values into roster student ids, then rename.
ALTER TABLE IF EXISTS public.face_embedding
    DROP CONSTRAINT IF EXISTS fk_face_embedding_school,
    DROP CONSTRAINT IF EXISTS face_embedding_face_profile_id_fkey,
    DROP CONSTRAINT IF EXISTS fk_face_embedding_profile,
    DROP CONSTRAINT IF EXISTS face_embedding_face_sample_id_fkey,
    DROP CONSTRAINT IF EXISTS fk_face_embedding_sample,
    DROP CONSTRAINT IF EXISTS face_embedding_model_id_fkey,
    DROP CONSTRAINT IF EXISTS fk_face_embedding_model,
    DROP COLUMN IF EXISTS school_id,
    DROP COLUMN IF EXISTS face_sample_id,
    DROP COLUMN IF EXISTS model_id;

DO $$
BEGIN
    IF to_regclass('public.face_profile') IS NOT NULL
       AND EXISTS (
           SELECT 1 FROM information_schema.columns
           WHERE table_schema = 'public'
             AND table_name = 'face_embedding'
             AND column_name = 'face_profile_id'
       ) THEN
        UPDATE public.face_embedding fe
        SET face_profile_id = brs.id
        FROM public.face_profile fp
        JOIN public.booking_roster_students brs
          ON brs.school_id = fp.school_id
         AND COALESCE(brs.student_id, brs.id) = fp.student_id
        WHERE fe.face_profile_id = fp.id;
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'face_embedding'
          AND column_name = 'face_profile_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'face_embedding'
          AND column_name = 'roster_student_id'
    ) THEN
        ALTER TABLE public.face_embedding
            RENAME COLUMN face_profile_id TO roster_student_id;
    END IF;
END $$;

-- Convert attendance match log profile references into roster student ids, then rename.
ALTER TABLE IF EXISTS public.face_attendance_match_log
    DROP CONSTRAINT IF EXISTS face_attendance_match_log_matched_face_profile_id_fkey,
    DROP CONSTRAINT IF EXISTS fk_face_attendance_match_log_matched_profile,
    DROP CONSTRAINT IF EXISTS fk_face_attendance_log_matched_profile,
    DROP CONSTRAINT IF EXISTS fk_face_attendance_log_matched_roster;

DO $$
BEGIN
    IF to_regclass('public.face_profile') IS NOT NULL
       AND EXISTS (
           SELECT 1 FROM information_schema.columns
           WHERE table_schema = 'public'
             AND table_name = 'face_attendance_match_log'
             AND column_name = 'matched_face_profile_id'
       ) THEN
        UPDATE public.face_attendance_match_log log
        SET matched_face_profile_id = brs.id
        FROM public.face_profile fp
        JOIN public.booking_roster_students brs
          ON brs.school_id = fp.school_id
         AND COALESCE(brs.student_id, brs.id) = fp.student_id
        WHERE log.matched_face_profile_id = fp.id;
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'face_attendance_match_log'
          AND column_name = 'matched_face_profile_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'face_attendance_match_log'
          AND column_name = 'matched_roster_student_id'
    ) THEN
        ALTER TABLE public.face_attendance_match_log
            RENAME COLUMN matched_face_profile_id TO matched_roster_student_id;
    END IF;
END $$;

DROP INDEX IF EXISTS public.idx_face_embedding_active_school_profile;
DROP INDEX IF EXISTS public.idx_face_embedding_active_profile;
DROP INDEX IF EXISTS public.idx_face_embedding_profile;
DROP INDEX IF EXISTS public.idx_face_sample_profile_accepted_captured;
DROP INDEX IF EXISTS public.idx_face_profile_school_status;
DROP TRIGGER IF EXISTS trg_face_embedding_school_id ON public.face_embedding;
DROP FUNCTION IF EXISTS public.set_face_embedding_school_id();

DROP TABLE IF EXISTS public.face_sample CASCADE;
DROP TABLE IF EXISTS public.face_model CASCADE;
DROP TABLE IF EXISTS public.face_profile CASCADE;

ALTER TABLE IF EXISTS parent.face_sample_submissions
    DROP COLUMN IF EXISTS face_sample_id,
    DROP COLUMN IF EXISTS face_profile_id;

-- Normalize attendance to the same roster-student identity used by face embeddings.
ALTER TABLE IF EXISTS public.attendance_sessions
    DROP CONSTRAINT IF EXISTS fk_attendance_sessions_booking,
    DROP CONSTRAINT IF EXISTS fk_attendance_sessions_operation_plan;

WITH migrated_attendance_sessions AS (
    SELECT session_row.id AS session_id,
           op.id AS operation_plan_id,
           row_number() OVER (PARTITION BY session_row.id ORDER BY op.id) AS row_rank
    FROM public.attendance_sessions session_row
    JOIN public.operation_plans op ON op.booking_id = session_row.tour_id
    WHERE NOT EXISTS (
        SELECT 1
        FROM public.operation_plans direct_op
        WHERE direct_op.id = session_row.tour_id
    )
)
UPDATE public.attendance_sessions session_row
SET tour_id = migrated.operation_plan_id,
    updated_at = now()
FROM migrated_attendance_sessions migrated
WHERE session_row.id = migrated.session_id
  AND migrated.row_rank = 1;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_attendance_sessions_operation_plan'
          AND conrelid = 'public.attendance_sessions'::regclass
    ) THEN
        ALTER TABLE public.attendance_sessions
            ADD CONSTRAINT fk_attendance_sessions_operation_plan
            FOREIGN KEY (tour_id) REFERENCES public.operation_plans(id) ON DELETE CASCADE
            NOT VALID;
    END IF;
END $$;

ALTER TABLE IF EXISTS public.attendance_records
    DROP CONSTRAINT IF EXISTS attendance_records_student_id_fkey,
    DROP CONSTRAINT IF EXISTS fk_attendance_records_student,
    DROP CONSTRAINT IF EXISTS uq_attendance_records_session_student,
    DROP CONSTRAINT IF EXISTS uq_attendance_records_session_roster_student;

UPDATE public.attendance_records record_row
SET student_id = brs.id,
    updated_at = now()
FROM public.attendance_sessions session_row
JOIN public.booking_roster_students brs ON brs.operation_plan_id = session_row.tour_id
WHERE record_row.session_id = session_row.id
  AND COALESCE(brs.student_id, brs.id) = record_row.student_id
  AND record_row.student_id <> brs.id
  AND brs.roster_status = 'ACTIVE'
  AND NOT EXISTS (
      SELECT 1
      FROM public.booking_roster_students direct_brs
      WHERE direct_brs.id = record_row.student_id
  );

WITH ranked_attendance_records AS (
    SELECT id,
           row_number() OVER (
               PARTITION BY session_id, student_id
               ORDER BY
                   CASE final_status
                       WHEN 'PRESENT' THEN 1
                       WHEN 'LATE' THEN 2
                       WHEN 'ABSENT' THEN 3
                       ELSE 4
                   END,
                   updated_at DESC NULLS LAST,
                   created_at DESC NULLS LAST,
                   id DESC
           ) AS row_rank
    FROM public.attendance_records
)
DELETE FROM public.attendance_records record_row
USING ranked_attendance_records ranked
WHERE record_row.id = ranked.id
  AND ranked.row_rank > 1;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_face_attendance_log_operation_plan'
          AND conrelid = 'public.face_attendance_match_log'::regclass
    ) THEN
        ALTER TABLE public.face_attendance_match_log
            ADD CONSTRAINT fk_face_attendance_log_operation_plan
            FOREIGN KEY (tour_id) REFERENCES public.operation_plans(id) ON DELETE CASCADE
            NOT VALID;
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'attendance_records'
          AND column_name = 'student_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'attendance_records'
          AND column_name = 'roster_student_id'
    ) THEN
        ALTER TABLE public.attendance_records
            RENAME COLUMN student_id TO roster_student_id;
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_attendance_records_roster_student'
          AND conrelid = 'public.attendance_records'::regclass
    ) THEN
        ALTER TABLE public.attendance_records
            ADD CONSTRAINT fk_attendance_records_roster_student
            FOREIGN KEY (roster_student_id) REFERENCES public.booking_roster_students(id) ON DELETE CASCADE
            NOT VALID;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'uq_attendance_records_session_roster_student'
          AND conrelid = 'public.attendance_records'::regclass
    ) THEN
        ALTER TABLE public.attendance_records
            ADD CONSTRAINT uq_attendance_records_session_roster_student
            UNIQUE (session_id, roster_student_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_attendance_records_roster_student_required'
          AND conrelid = 'public.attendance_records'::regclass
    ) THEN
        ALTER TABLE public.attendance_records
            ADD CONSTRAINT ck_attendance_records_roster_student_required
            CHECK (roster_student_id IS NOT NULL) NOT VALID;
    END IF;

    IF to_regclass('public.face_attendance_match_log') IS NOT NULL
       AND EXISTS (
           SELECT 1 FROM information_schema.columns
           WHERE table_schema = 'public'
             AND table_name = 'attendance_records'
             AND column_name = 'source_match_log_id'
       )
       AND NOT EXISTS (
           SELECT 1 FROM pg_constraint
           WHERE conname = 'fk_attendance_records_source_match_log'
             AND conrelid = 'public.attendance_records'::regclass
       ) THEN
        ALTER TABLE public.attendance_records
            ADD CONSTRAINT fk_attendance_records_source_match_log
            FOREIGN KEY (source_match_log_id) REFERENCES public.face_attendance_match_log(id) ON DELETE SET NULL
            NOT VALID;
    END IF;
END $$;

ALTER TABLE IF EXISTS public.attendance_audit_events
    DROP CONSTRAINT IF EXISTS attendance_audit_events_student_id_fkey,
    DROP CONSTRAINT IF EXISTS fk_attendance_audit_events_student,
    DROP CONSTRAINT IF EXISTS fk_attendance_audit_events_roster_student;

UPDATE public.attendance_audit_events audit_row
SET student_id = brs.id
FROM public.attendance_sessions session_row
JOIN public.booking_roster_students brs ON brs.operation_plan_id = session_row.tour_id
WHERE audit_row.session_id = session_row.id
  AND COALESCE(brs.student_id, brs.id) = audit_row.student_id
  AND audit_row.student_id <> brs.id
  AND audit_row.student_id IS NOT NULL
  AND brs.roster_status = 'ACTIVE'
  AND NOT EXISTS (
      SELECT 1
      FROM public.booking_roster_students direct_brs
      WHERE direct_brs.id = audit_row.student_id
  );

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'attendance_audit_events'
          AND column_name = 'student_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'attendance_audit_events'
          AND column_name = 'roster_student_id'
    ) THEN
        ALTER TABLE public.attendance_audit_events
            RENAME COLUMN student_id TO roster_student_id;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_attendance_audit_events_roster_student'
          AND conrelid = 'public.attendance_audit_events'::regclass
    ) THEN
        ALTER TABLE public.attendance_audit_events
            ADD CONSTRAINT fk_attendance_audit_events_roster_student
            FOREIGN KEY (roster_student_id) REFERENCES public.booking_roster_students(id) ON DELETE SET NULL
            NOT VALID;
    END IF;
END $$;

WITH migrated_face_attendance_logs AS (
    SELECT log_row.id AS log_id,
           op.id AS operation_plan_id,
           row_number() OVER (PARTITION BY log_row.id ORDER BY op.id) AS row_rank
    FROM public.face_attendance_match_log log_row
    JOIN public.operation_plans op ON op.booking_id = log_row.tour_id
    WHERE NOT EXISTS (
        SELECT 1
        FROM public.operation_plans direct_op
        WHERE direct_op.id = log_row.tour_id
    )
)
UPDATE public.face_attendance_match_log log_row
SET tour_id = migrated.operation_plan_id
FROM migrated_face_attendance_logs migrated
WHERE log_row.id = migrated.log_id
  AND migrated.row_rank = 1;

UPDATE public.face_attendance_match_log log_row
SET detected_student_id = brs.id
FROM public.attendance_sessions session_row
JOIN public.booking_roster_students brs ON brs.operation_plan_id = session_row.tour_id
WHERE log_row.attendance_session_id = session_row.id
  AND COALESCE(brs.student_id, brs.id) = log_row.detected_student_id
  AND log_row.detected_student_id <> brs.id
  AND log_row.detected_student_id IS NOT NULL
  AND brs.roster_status = 'ACTIVE'
  AND NOT EXISTS (
      SELECT 1
      FROM public.booking_roster_students direct_brs
      WHERE direct_brs.id = log_row.detected_student_id
  );

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'face_attendance_match_log'
          AND column_name = 'detected_student_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'face_attendance_match_log'
          AND column_name = 'detected_roster_student_id'
    ) THEN
        ALTER TABLE public.face_attendance_match_log
            RENAME COLUMN detected_student_id TO detected_roster_student_id;
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'face_attendance_match_log'
          AND column_name = 'detected_roster_student_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_face_attendance_log_detected_roster'
          AND conrelid = 'public.face_attendance_match_log'::regclass
    ) THEN
        ALTER TABLE public.face_attendance_match_log
            ADD CONSTRAINT fk_face_attendance_log_detected_roster
            FOREIGN KEY (detected_roster_student_id) REFERENCES public.booking_roster_students(id) ON DELETE SET NULL
            NOT VALID;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_attendance_records_roster_session
    ON public.attendance_records (roster_student_id, session_id);

CREATE INDEX IF NOT EXISTS idx_attendance_audit_roster_created
    ON public.attendance_audit_events (roster_student_id, created_at DESC)
    WHERE roster_student_id IS NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_face_embedding_roster_student'
          AND conrelid = 'public.face_embedding'::regclass
    ) THEN
        ALTER TABLE public.face_embedding
            ADD CONSTRAINT fk_face_embedding_roster_student
            FOREIGN KEY (roster_student_id) REFERENCES public.booking_roster_students(id) ON DELETE CASCADE
            NOT VALID;
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_face_embedding_status'
          AND conrelid = 'public.face_embedding'::regclass
    ) THEN
        ALTER TABLE public.face_embedding
            ADD CONSTRAINT ck_face_embedding_status
            CHECK (status IN ('ACTIVE', 'REVOKED', 'DELETED')) NOT VALID;
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_face_embedding_roster_student_required'
          AND conrelid = 'public.face_embedding'::regclass
    ) THEN
        ALTER TABLE public.face_embedding
            ADD CONSTRAINT ck_face_embedding_roster_student_required
            CHECK (roster_student_id IS NOT NULL) NOT VALID;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_face_embedding_active_roster
    ON public.face_embedding (roster_student_id)
    WHERE status = 'ACTIVE';

WITH ranked_primary_embeddings AS (
    SELECT id,
           row_number() OVER (
               PARTITION BY roster_student_id
               ORDER BY created_at DESC NULLS LAST, id DESC
           ) AS rank_in_student
    FROM public.face_embedding
    WHERE status = 'ACTIVE'
      AND is_primary = true
)
UPDATE public.face_embedding fe
SET is_primary = false
FROM ranked_primary_embeddings ranked
WHERE fe.id = ranked.id
  AND ranked.rank_in_student > 1;

CREATE UNIQUE INDEX IF NOT EXISTS uq_face_embedding_primary_active_roster
    ON public.face_embedding (roster_student_id)
    WHERE is_primary = true AND status = 'ACTIVE';

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'face_attendance_match_log'
          AND column_name = 'matched_roster_student_id'
    ) AND NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_face_attendance_log_matched_roster'
          AND conrelid = 'public.face_attendance_match_log'::regclass
    ) THEN
        ALTER TABLE public.face_attendance_match_log
            ADD CONSTRAINT fk_face_attendance_log_matched_roster
            FOREIGN KEY (matched_roster_student_id) REFERENCES public.booking_roster_students(id) ON DELETE SET NULL
            NOT VALID;
    END IF;
END $$;

DO $$
BEGIN
    ALTER TABLE IF EXISTS public.tour_media
        DROP CONSTRAINT IF EXISTS fk_tour_media_booking;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_tour_media_operation_plan'
          AND conrelid = 'public.tour_media'::regclass
    ) THEN
        ALTER TABLE public.tour_media
            ADD CONSTRAINT fk_tour_media_operation_plan
            FOREIGN KEY (tour_id) REFERENCES public.operation_plans(id) ON DELETE CASCADE
            NOT VALID;
    END IF;
END $$;

ALTER TABLE IF EXISTS public.media_face_matches
    DROP CONSTRAINT IF EXISTS fkcb1k375gfbm6qayilydvlycaj;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_media_face_matches_media'
          AND conrelid = 'public.media_face_matches'::regclass
    ) THEN
        ALTER TABLE public.media_face_matches
            ADD CONSTRAINT fk_media_face_matches_media
            FOREIGN KEY (media_id) REFERENCES public.tour_media(id) ON DELETE CASCADE
            NOT VALID;
    END IF;
END $$;

UPDATE public.media_face_matches mfm
SET student_id = brs.id,
    student_display_name = COALESCE(mfm.student_display_name, brs.full_name_masked)
FROM public.tour_media tm
JOIN public.booking_roster_students brs
  ON brs.operation_plan_id = tm.tour_id
WHERE mfm.media_id = tm.id
  AND COALESCE(brs.student_id, brs.id) = mfm.student_id
  AND mfm.student_id IS NOT NULL
  AND mfm.student_id <> brs.id
  AND brs.roster_status = 'ACTIVE'
  AND NOT EXISTS (
      SELECT 1
      FROM public.booking_roster_students direct_brs
      WHERE direct_brs.id = mfm.student_id
  );

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_media_face_matches_roster_student'
          AND conrelid = 'public.media_face_matches'::regclass
    ) THEN
        ALTER TABLE public.media_face_matches
            ADD CONSTRAINT fk_media_face_matches_roster_student
            FOREIGN KEY (student_id) REFERENCES public.booking_roster_students(id) ON DELETE SET NULL
            NOT VALID;
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname IN ('ck_media_face_match_status', 'ck_media_face_matches_status')
          AND conrelid = 'public.media_face_matches'::regclass
    ) THEN
        ALTER TABLE public.media_face_matches
            ADD CONSTRAINT ck_media_face_match_status
            CHECK (match_status IN ('MATCHED', 'UNKNOWN', 'LOW_CONFIDENCE')) NOT VALID;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_media_face_match_confidence'
          AND conrelid = 'public.media_face_matches'::regclass
    ) THEN
        ALTER TABLE public.media_face_matches
            ADD CONSTRAINT ck_media_face_match_confidence
            CHECK (confidence >= 0 AND confidence <= 1) NOT VALID;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_media_face_match_student_required'
          AND conrelid = 'public.media_face_matches'::regclass
    ) THEN
        ALTER TABLE public.media_face_matches
            ADD CONSTRAINT ck_media_face_match_student_required
            CHECK (match_status <> 'MATCHED' OR student_id IS NOT NULL) NOT VALID;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_tour_media_tour_face_status
    ON public.tour_media (tour_id, face_processing_status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_media_face_matches_media_status
    ON public.media_face_matches (media_id, match_status);

CREATE INDEX IF NOT EXISTS idx_media_face_matches_student_status
    ON public.media_face_matches (student_id, match_status, confidence DESC)
    WHERE student_id IS NOT NULL;
