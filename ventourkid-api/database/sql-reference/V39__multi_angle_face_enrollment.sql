-- Store the five source images used to create one canonical face embedding.
-- This keeps the normalized V38 model: roster student is the face identity,
-- face_embedding stores comparison vectors, and document_metadata stores S3 objects.

CREATE TABLE IF NOT EXISTS public.face_enrollment_capture (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    enrollment_batch_id uuid NOT NULL,
    roster_student_id uuid NOT NULL REFERENCES public.booking_roster_students(id) ON DELETE CASCADE,
    document_metadata_id uuid NOT NULL REFERENCES public.document_metadata(id) ON DELETE RESTRICT,
    image_url text NOT NULL,
    storage_provider varchar(50) NOT NULL DEFAULT 'S3',
    pose varchar(30) NOT NULL,
    quality_score numeric(8,4),
    detected_face_count integer NOT NULL DEFAULT 0,
    provider_face_id varchar(255),
    bounding_box text,
    accepted boolean NOT NULL DEFAULT true,
    captured_by uuid REFERENCES public.accounts(id) ON DELETE SET NULL,
    captured_at timestamp with time zone NOT NULL DEFAULT now(),
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT ck_face_enrollment_capture_pose
        CHECK (pose IN ('CENTER', 'RIGHT', 'LEFT', 'UP', 'DOWN')),
    CONSTRAINT ck_face_enrollment_capture_detected_count
        CHECK (detected_face_count >= 0)
);

CREATE INDEX IF NOT EXISTS idx_face_enrollment_capture_roster_created
    ON public.face_enrollment_capture (roster_student_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_face_enrollment_capture_batch_pose
    ON public.face_enrollment_capture (enrollment_batch_id, pose);

CREATE INDEX IF NOT EXISTS idx_face_enrollment_capture_document
    ON public.face_enrollment_capture (document_metadata_id);
