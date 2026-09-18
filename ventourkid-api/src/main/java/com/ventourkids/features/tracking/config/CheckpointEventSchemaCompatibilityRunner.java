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
public class CheckpointEventSchemaCompatibilityRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CheckpointEventSchemaCompatibilityRunner.class);

    private final JdbcTemplate jdbcTemplate;

    public CheckpointEventSchemaCompatibilityRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute(
                    "ALTER TABLE operation_checkpoint_events DROP CONSTRAINT IF EXISTS ck_checkpoint_event_type");
            jdbcTemplate.execute("""
                    ALTER TABLE operation_checkpoint_events
                    ADD CONSTRAINT ck_checkpoint_event_type
                    CHECK (event_type IN ('ARRIVAL', 'DEPARTURE', 'ACTIVITY_DONE'))
                    """);
        } catch (RuntimeException exception) {
            log.warn(
                    "Unable to update operation_checkpoint_events.event_type check; ACTIVITY_DONE may fail until V118 is applied",
                    exception);
        }
    }
}
