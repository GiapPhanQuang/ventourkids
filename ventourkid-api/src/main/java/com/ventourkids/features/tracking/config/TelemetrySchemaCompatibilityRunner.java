package com.ventourkids.features.tracking.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(42)
public class TelemetrySchemaCompatibilityRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TelemetrySchemaCompatibilityRunner.class);

    private final JdbcTemplate jdbcTemplate;

    public TelemetrySchemaCompatibilityRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("ALTER TABLE telemetry_events DROP CONSTRAINT IF EXISTS ck_telemetry_measurements");
            jdbcTemplate.execute("""
                    ALTER TABLE telemetry_events
                    DROP COLUMN IF EXISTS heading_degrees,
                    DROP COLUMN IF EXISTS altitude_meters,
                    DROP COLUMN IF EXISTS quality_flags
                    """);
        } catch (RuntimeException exception) {
            log.warn("Unable to drop unused telemetry_events columns; apply V117 if inserts start failing",
                    exception);
        }
    }
}
