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
        } catch (RuntimeException exception) {
            log.warn("Unable to align tour_media schema with operation_plan tour ids; media upload may fail until the Supabase schema is updated", exception);
        }
    }
}
