CREATE TABLE IF NOT EXISTS public.media_face_matches (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    media_id uuid NOT NULL REFERENCES public.tour_media(id) ON DELETE CASCADE,
    student_id uuid NULL REFERENCES public.booking_roster_students(id) ON DELETE SET NULL,
    student_display_name varchar(255),
    confidence numeric,
    bounding_box text,
    provider varchar(64) NOT NULL DEFAULT 'InsightFace',
    provider_face_id varchar(255),
    match_status varchar(32) NOT NULL CHECK (
        match_status IN ('MATCHED', 'UNKNOWN', 'LOW_CONFIDENCE')
    ),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_media_face_matches_media_id
    ON public.media_face_matches(media_id);

CREATE INDEX IF NOT EXISTS idx_media_face_matches_student_id
    ON public.media_face_matches(student_id);

CREATE INDEX IF NOT EXISTS idx_media_face_matches_status_confidence
    ON public.media_face_matches(match_status, confidence);

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'tour_media'
          AND column_name = 'face_matches'
    ) THEN
        INSERT INTO public.media_face_matches (
            id,
            media_id,
            student_id,
            student_display_name,
            confidence,
            bounding_box,
            provider,
            provider_face_id,
            match_status,
            created_at
        )
        SELECT
            CASE
                WHEN COALESCE(face.value->>'id', '') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                THEN (face.value->>'id')::uuid
                ELSE gen_random_uuid()
            END,
            tm.id,
            CASE
                WHEN COALESCE(face.value->>'studentId', face.value->>'student_id', '') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                THEN COALESCE(face.value->>'studentId', face.value->>'student_id')::uuid
                ELSE NULL
            END,
            NULLIF(COALESCE(face.value->>'studentDisplayName', face.value->>'student_display_name'), ''),
            CASE
                WHEN COALESCE(face.value->>'confidence', '') ~ '^-?[0-9]+(\.[0-9]+)?$'
                THEN (face.value->>'confidence')::numeric
                ELSE NULL
            END,
            NULLIF(COALESCE(face.value->>'boundingBox', face.value->>'bounding_box'), ''),
            COALESCE(NULLIF(face.value->>'provider', ''), 'InsightFace'),
            NULLIF(COALESCE(face.value->>'providerFaceId', face.value->>'provider_face_id'), ''),
            CASE
                WHEN COALESCE(face.value->>'matchStatus', face.value->>'match_status') IN ('MATCHED', 'UNKNOWN', 'LOW_CONFIDENCE')
                THEN COALESCE(face.value->>'matchStatus', face.value->>'match_status')
                ELSE 'UNKNOWN'
            END,
            COALESCE(tm.updated_at, tm.created_at, now())
        FROM public.tour_media tm
        CROSS JOIN LATERAL jsonb_array_elements(COALESCE(tm.face_matches, '[]'::jsonb)) AS face(value)
        WHERE NOT EXISTS (
            SELECT 1
            FROM public.media_face_matches existing
            WHERE existing.media_id = tm.id
        );
    END IF;
END $$;
