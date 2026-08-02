package com.ventourkids.features.media.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Keeps optional tour media columns in step with Supabase databases that were
 * created before activity/checkpoint/group metadata was added to trip media.
 */
@Component
public class TourMediaSchemaCompatibilityRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(TourMediaSchemaCompatibilityRunner.class);

    private final JdbcTemplate jdbcTemplate;

    public TourMediaSchemaCompatibilityRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("ALTER TABLE IF EXISTS public.tour_media ADD COLUMN IF NOT EXISTS group_id uuid");
            jdbcTemplate.execute("""
                    ALTER TABLE IF EXISTS public.tour_media
                    ADD COLUMN IF NOT EXISTS interactions jsonb NOT NULL DEFAULT jsonb_build_object(
                        'likes', '[]'::jsonb,
                        'comments', '[]'::jsonb
                    )
                    """);
            jdbcTemplate.execute("""
                    UPDATE public.tour_media
                    SET interactions = jsonb_build_object(
                        'likes', COALESCE(interactions->'likes', '[]'::jsonb),
                        'comments', COALESCE(interactions->'comments', '[]'::jsonb)
                    )
                    WHERE interactions IS NULL
                       OR jsonb_typeof(interactions) <> 'object'
                       OR jsonb_typeof(COALESCE(interactions->'likes', '[]'::jsonb)) <> 'array'
                       OR jsonb_typeof(COALESCE(interactions->'comments', '[]'::jsonb)) <> 'array'
                    """);
            jdbcTemplate.execute("""
                    CREATE INDEX IF NOT EXISTS idx_tour_media_interactions_gin
                    ON public.tour_media USING gin (interactions)
                    """);
            jdbcTemplate.execute("""
                    UPDATE public.tour_media tm
                    SET tour_id = op.id
                    FROM public.operation_plans op
                    WHERE tm.tour_id = op.booking_id
                      AND NOT EXISTS (
                          SELECT 1
                          FROM public.operation_plans current_op
                          WHERE current_op.id = tm.tour_id
                      )
                    """);
            jdbcTemplate.execute("""
                    DO $$
                    DECLARE
                        constraint_name text;
                    BEGIN
                        FOR constraint_name IN
                            SELECT con.conname
                            FROM pg_constraint con
                            JOIN pg_class rel ON rel.oid = con.conrelid
                            JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
                            JOIN pg_class ref_rel ON ref_rel.oid = con.confrelid
                            JOIN pg_namespace ref_nsp ON ref_nsp.oid = ref_rel.relnamespace
                            JOIN unnest(con.conkey) AS key_attnum ON true
                            JOIN pg_attribute att
                              ON att.attrelid = rel.oid
                             AND att.attnum = key_attnum
                            WHERE nsp.nspname = 'public'
                              AND rel.relname = 'tour_media'
                              AND att.attname = 'tour_id'
                              AND ref_nsp.nspname = 'public'
                              AND ref_rel.relname = 'bookings'
                              AND con.contype = 'f'
                        LOOP
                            EXECUTE format('ALTER TABLE public.tour_media DROP CONSTRAINT IF EXISTS %I', constraint_name);
                        END LOOP;
                    END $$;
                    """);
            jdbcTemplate.execute("""
                    DO $$
                    BEGIN
                        IF NOT EXISTS (
                            SELECT 1
                            FROM pg_constraint con
                            JOIN pg_class rel ON rel.oid = con.conrelid
                            JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
                            WHERE nsp.nspname = 'public'
                              AND rel.relname = 'tour_media'
                              AND con.conname = 'fk_tour_media_operation_plan'
                        ) THEN
                            ALTER TABLE public.tour_media
                            ADD CONSTRAINT fk_tour_media_operation_plan
                            FOREIGN KEY (tour_id) REFERENCES public.operation_plans(id);
                        END IF;
                    END $$;
                    """);
            jdbcTemplate.execute("""
                    CREATE INDEX IF NOT EXISTS idx_tour_media_tour_id
                    ON public.tour_media(tour_id)
                    """);
            jdbcTemplate.execute("""
                    CREATE INDEX IF NOT EXISTS idx_tour_media_group_id
                    ON public.tour_media(group_id)
                    """);
            jdbcTemplate.execute("""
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
                    )
                    """);
            jdbcTemplate.execute("""
                    CREATE INDEX IF NOT EXISTS idx_media_face_matches_media_id
                    ON public.media_face_matches(media_id)
                    """);
            jdbcTemplate.execute("""
                    CREATE INDEX IF NOT EXISTS idx_media_face_matches_student_id
                    ON public.media_face_matches(student_id)
                    """);
            jdbcTemplate.execute("""
                    CREATE INDEX IF NOT EXISTS idx_media_face_matches_status_confidence
                    ON public.media_face_matches(match_status, confidence)
                    """);
            jdbcTemplate.execute("""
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
                                    WHEN COALESCE(face.value->>'confidence', '') ~ '^-?[0-9]+(\\.[0-9]+)?$'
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
                    """);
        } catch (RuntimeException exception) {
            log.warn("Unable to align tour media schema; media upload or face matching may fail until the Supabase schema is updated", exception);
        }
    }
}
