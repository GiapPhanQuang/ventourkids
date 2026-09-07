package com.ventourkids.features.tracking.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(41)
public class TrackingAlertSchemaCompatibilityRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TrackingAlertSchemaCompatibilityRunner.class);

    private final JdbcTemplate jdbcTemplate;

    public TrackingAlertSchemaCompatibilityRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("""
                    DELETE FROM tracking_alerts
                    WHERE alert_type NOT IN (
                        'LOW_BATTERY', 'GPS_SIGNAL_LOST', 'GPS_GAP_OVERRIDE',
                        'GEOFENCE_ENTER', 'GEOFENCE_EXIT')
                    """);
            jdbcTemplate.execute("ALTER TABLE tracking_alerts DROP CONSTRAINT IF EXISTS ck_tracking_alert_type");
            jdbcTemplate.execute("""
                    ALTER TABLE tracking_alerts
                    ADD CONSTRAINT ck_tracking_alert_type
                    CHECK (alert_type IN (
                        'LOW_BATTERY', 'GPS_SIGNAL_LOST', 'GPS_GAP_OVERRIDE',
                        'GEOFENCE_ENTER', 'GEOFENCE_EXIT'
                    ))
                    """);
        } catch (RuntimeException exception) {
            log.warn("Unable to update tracking_alerts.alert_type check; GPS/geofence alerts may fail until V116 is applied",
                    exception);
        }
    }
}
