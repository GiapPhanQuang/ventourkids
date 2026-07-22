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
                    CREATE INDEX IF NOT EXISTS idx_tour_media_group_id
                    ON public.tour_media(group_id)
                    """);
        } catch (RuntimeException exception) {
            log.warn("Unable to ensure tour_media.group_id exists; media upload may fail until the Supabase schema is updated", exception);
        }
    }
}
