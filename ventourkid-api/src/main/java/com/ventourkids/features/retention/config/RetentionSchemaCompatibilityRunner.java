package com.ventourkids.features.retention.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Aligns post-tour retention columns for environments that apply SQL-reference
 * scripts manually (ddl-auto=none). Does not create a schedule table.
 */
@Component
@Order(40)
public class RetentionSchemaCompatibilityRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RetentionSchemaCompatibilityRunner.class);

    private final JdbcTemplate jdbcTemplate;

    public RetentionSchemaCompatibilityRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("DROP TABLE IF EXISTS public.data_retention_schedules");
            jdbcTemplate.execute("""
                    ALTER TABLE IF EXISTS public.tour_media
                    ADD COLUMN IF NOT EXISTS incident_id UUID
                    """);
            jdbcTemplate.execute("""
                    CREATE INDEX IF NOT EXISTS idx_tour_media_incident_id
                    ON public.tour_media (incident_id)
                    WHERE incident_id IS NOT NULL
                    """);
        } catch (RuntimeException exception) {
            log.warn("Unable to align data retention schema; post-tour purge jobs may fail until schema is updated",
                    exception);
        }
    }
}
