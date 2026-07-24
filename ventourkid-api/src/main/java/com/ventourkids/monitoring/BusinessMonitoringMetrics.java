package com.ventourkids.monitoring;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Low-cardinality business and Supabase/Postgres health metrics exposed through
 * /actuator/prometheus. Queries are cached on a schedule so Prometheus scrapes
 * do not directly fan out into Supabase.
 */
@Component
public class BusinessMonitoringMetrics {
    private static final Logger log = LoggerFactory.getLogger(BusinessMonitoringMetrics.class);

    private static final String[] BOOKING_STATUSES = {
            "DRAFT", "PENDING", "IN_CONSULTATION", "PROPOSAL_SENT", "ACCEPTED",
            "CONTRACT_UPLOADED", "CONTRACT_APPROVED", "CONFIRMED", "ONGOING",
            "CANCELLED", "COMPLETED"
    };
    private static final String[] OPERATION_RISK_CHECKS = {
            "not_ready_near_departure", "roster_unlocked_near_departure", "missing_lead_operator"
    };
    private static final String[] ACCOUNT_STATUSES = {
            "LOCKED", "SUSPENDED", "DEACTIVATED", "ANONYMIZED",
            "PENDING_SCHOOL_REVIEW", "PHONE_VERIFICATION_PENDING",
            "ADMIN_APPROVAL_PENDING", "REVISION_REQUIRED", "FINAL_REJECTED"
    };
    private static final String[] ROSTER_IMPORT_STATUSES = {
            "STARTED", "SUCCESS", "PARTIAL_SUCCESS", "FAILED", "REJECTED", "ANONYMIZED"
    };
    private static final String[] FACE_PROCESSING_STATUSES = {
            "NOT_REQUIRED", "PROCESSING", "COMPLETED", "FAILED"
    };
    private static final String[] LIVESTREAM_STATUSES = {
            "PENDING", "LIVE", "ENDED", "ERROR"
    };

    private final JdbcTemplate jdbcTemplate;
    private final MeterRegistry meterRegistry;
    private final Map<String, AtomicReference<Double>> values = new ConcurrentHashMap<>();
    private final Set<String> warnedMetrics = ConcurrentHashMap.newKeySet();

    public BusinessMonitoringMetrics(JdbcTemplate jdbcTemplate, MeterRegistry meterRegistry) {
        this.jdbcTemplate = jdbcTemplate;
        this.meterRegistry = meterRegistry;
        registerGauges();
    }

    @PostConstruct
    void refreshOnStartup() {
        refresh();
    }

    @Scheduled(
            fixedDelayString = "${monitoring.business.refresh-interval-ms:60000}",
            initialDelayString = "${monitoring.business.initial-delay-ms:30000}"
    )
    public void refresh() {
        refreshDatabaseHealth();
        refreshBookingWorkflow();
        refreshOperationWorkflow();
        refreshSecurity();
        refreshRoster();
        refreshMediaFaceProcessing();
        refreshLivestream();
    }

    private void registerGauges() {
        gauge("ventourkids.db.lock.waiters", Tags.empty());
        gauge("ventourkids.db.slow.queries", Tags.of("threshold", "30s"));

        for (String status : BOOKING_STATUSES) {
            gauge("ventourkids.booking.status", Tags.of("status", status));
        }
        gauge("ventourkids.booking.created.recent", Tags.of("window", "24h"));
        gauge("ventourkids.booking.stuck", Tags.of("state", "waiting_approval_48h"));

        for (String check : OPERATION_RISK_CHECKS) {
            gauge("ventourkids.operation.plan.risk", Tags.of("check", check, "window", "7d"));
        }

        for (String status : ACCOUNT_STATUSES) {
            gauge("ventourkids.security.account.status", Tags.of("status", status));
        }
        gauge("ventourkids.security.admin.permission.changes.recent", Tags.of("window", "1h"));

        for (String status : ROSTER_IMPORT_STATUSES) {
            gauge("ventourkids.roster.import.status", Tags.of("status", status));
        }
        gauge("ventourkids.roster.import.failed.recent", Tags.of("window", "24h"));
        gauge("ventourkids.roster.students.missing.parent.contact", Tags.empty());
        gauge("ventourkids.roster.duplicate.identity", Tags.empty());
        gauge("ventourkids.roster.retention.overdue", Tags.empty());

        for (String status : FACE_PROCESSING_STATUSES) {
            gauge("ventourkids.media.face.processing.status", Tags.of("status", status));
        }
        gauge("ventourkids.media.face.processing.failed.recent", Tags.of("window", "1h"));
        gauge("ventourkids.media.face.processing.stuck", Tags.of("threshold", "15m"));

        for (String status : LIVESTREAM_STATUSES) {
            gauge("ventourkids.livestream.sessions", Tags.of("status", status));
        }
        gauge("ventourkids.livestream.active.rooms", Tags.empty());
        gauge("ventourkids.livestream.viewer.count", Tags.empty());
        gauge("ventourkids.livestream.stuck", Tags.of("state", "live_without_update_30m"));
    }

    private void refreshDatabaseHealth() {
        setCount("ventourkids.db.lock.waiters", Tags.empty(), """
                SELECT count(*)
                FROM pg_stat_activity
                WHERE datname = current_database()
                  AND wait_event_type = 'Lock'
                """);
        setCount("ventourkids.db.slow.queries", Tags.of("threshold", "30s"), """
                SELECT count(*)
                FROM pg_stat_activity
                WHERE datname = current_database()
                  AND state = 'active'
                  AND query_start IS NOT NULL
                  AND now() - query_start > interval '30 seconds'
                  AND query NOT ILIKE '%pg_stat_activity%'
                """);
    }

    private void refreshBookingWorkflow() {
        resetStatuses("ventourkids.booking.status", "status", BOOKING_STATUSES);
        setGroupedCounts("ventourkids.booking.status", "status", BOOKING_STATUSES, """
                SELECT status, count(*) AS count
                FROM bookings
                GROUP BY status
                """);
        setCount("ventourkids.booking.created.recent", Tags.of("window", "24h"), """
                SELECT count(*)
                FROM bookings
                WHERE created_at >= now() - interval '24 hours'
                """);
        setCount("ventourkids.booking.stuck", Tags.of("state", "waiting_approval_48h"), """
                SELECT count(*)
                FROM bookings
                WHERE status IN ('PENDING', 'IN_CONSULTATION', 'PROPOSAL_SENT', 'CONTRACT_UPLOADED')
                  AND updated_at < now() - interval '48 hours'
                """);
    }

    private void refreshOperationWorkflow() {
        setCount("ventourkids.operation.plan.risk", Tags.of("check", "not_ready_near_departure", "window", "7d"), """
                SELECT count(*)
                FROM operation_plans
                WHERE planned_date BETWEEN current_date AND current_date + interval '7 days'
                  AND status NOT IN ('READY', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')
                """);
        setCount("ventourkids.operation.plan.risk", Tags.of("check", "roster_unlocked_near_departure", "window", "7d"), """
                SELECT count(*)
                FROM operation_plans
                WHERE planned_date BETWEEN current_date AND current_date + interval '7 days'
                  AND roster_locked_at IS NULL
                  AND status NOT IN ('COMPLETED', 'CANCELLED')
                """);
        setCount("ventourkids.operation.plan.risk", Tags.of("check", "missing_lead_operator", "window", "7d"), """
                SELECT count(*)
                FROM operation_plans
                WHERE planned_date BETWEEN current_date AND current_date + interval '7 days'
                  AND lead_operator_staff_profile_id IS NULL
                  AND status NOT IN ('COMPLETED', 'CANCELLED')
                """);
    }

    private void refreshSecurity() {
        resetStatuses("ventourkids.security.account.status", "status", ACCOUNT_STATUSES);
        setGroupedCounts("ventourkids.security.account.status", "status", ACCOUNT_STATUSES, """
                SELECT status, count(*) AS count
                FROM accounts
                WHERE status <> 'ACTIVE'
                GROUP BY status
                """);
        setCount("ventourkids.security.admin.permission.changes.recent", Tags.of("window", "1h"), """
                SELECT count(*)
                FROM audit_logs
                WHERE created_at >= now() - interval '1 hour'
                  AND (
                    lower(domain) IN ('security', 'auth', 'rbac', 'admin')
                    OR lower(action) LIKE '%permission%'
                    OR lower(action) LIKE '%role%'
                  )
                """);
    }

    private void refreshRoster() {
        resetStatuses("ventourkids.roster.import.status", "status", ROSTER_IMPORT_STATUSES);
        setGroupedCounts("ventourkids.roster.import.status", "status", ROSTER_IMPORT_STATUSES, """
                SELECT status, count(*) AS count
                FROM roster_import_batches
                GROUP BY status
                """);
        setCount("ventourkids.roster.import.failed.recent", Tags.of("window", "24h"), """
                SELECT count(*)
                FROM roster_import_batches
                WHERE status IN ('FAILED', 'PARTIAL_SUCCESS', 'REJECTED')
                  AND coalesce(completed_at, started_at) >= now() - interval '24 hours'
                """);
        setCount("ventourkids.roster.students.missing.parent.contact", Tags.empty(), """
                SELECT count(*)
                FROM booking_roster_students
                WHERE roster_status = 'ACTIVE'
                  AND parent_phone_hash IS NULL
                """);
        setCount("ventourkids.roster.duplicate.identity", Tags.empty(), """
                SELECT count(*)
                FROM (
                  SELECT roster_identity_hash
                  FROM booking_roster_students
                  WHERE roster_status = 'ACTIVE'
                  GROUP BY roster_identity_hash
                  HAVING count(*) > 1
                ) duplicate_identities
                """);
        setCount("ventourkids.roster.retention.overdue", Tags.empty(), """
                SELECT count(*)
                FROM booking_roster_students
                WHERE retention_expires_at < now()
                  AND anonymized_at IS NULL
                """);
    }

    private void refreshMediaFaceProcessing() {
        resetStatuses("ventourkids.media.face.processing.status", "status", FACE_PROCESSING_STATUSES);
        setGroupedCounts("ventourkids.media.face.processing.status", "status", FACE_PROCESSING_STATUSES, """
                SELECT face_processing_status AS status, count(*) AS count
                FROM tour_media
                GROUP BY face_processing_status
                """);
        setCount("ventourkids.media.face.processing.failed.recent", Tags.of("window", "1h"), """
                SELECT count(*)
                FROM tour_media
                WHERE face_processing_status = 'FAILED'
                  AND updated_at >= now() - interval '1 hour'
                """);
        setCount("ventourkids.media.face.processing.stuck", Tags.of("threshold", "15m"), """
                SELECT count(*)
                FROM tour_media
                WHERE face_processing_status = 'PROCESSING'
                  AND updated_at < now() - interval '15 minutes'
                """);
    }

    private void refreshLivestream() {
        resetStatuses("ventourkids.livestream.sessions", "status", LIVESTREAM_STATUSES);
        setGroupedCounts("ventourkids.livestream.sessions", "status", LIVESTREAM_STATUSES, """
                SELECT status, count(*) AS count
                FROM livestream_sessions
                GROUP BY status
                """);
        setCount("ventourkids.livestream.active.rooms", Tags.empty(), """
                SELECT count(*)
                FROM livestream_sessions
                WHERE status = 'LIVE'
                """);
        setCount("ventourkids.livestream.viewer.count", Tags.empty(), """
                SELECT coalesce(sum(viewer_count), 0)
                FROM livestream_sessions
                WHERE status = 'LIVE'
                """);
        setCount("ventourkids.livestream.stuck", Tags.of("state", "live_without_update_30m"), """
                SELECT count(*)
                FROM livestream_sessions
                WHERE status = 'LIVE'
                  AND updated_at < now() - interval '30 minutes'
                """);
    }

    private void setGroupedCounts(String metricName, String tagName, String[] knownTagValues, String sql) {
        try {
            jdbcTemplate.query(sql, resultSet -> {
                String status = resultSet.getString(1);
                long count = resultSet.getLong(2);
                if (status != null) {
                    set(metricName, Tags.of(tagName, status), count);
                }
            });
        } catch (RuntimeException exception) {
            markUnavailable(metricName, exception);
            for (String tagValue : knownTagValues) {
                set(metricName, Tags.of(tagName, tagValue), Double.NaN);
            }
        }
    }

    private void setCount(String metricName, Tags tags, String sql) {
        try {
            Long count = jdbcTemplate.queryForObject(sql, Long.class);
            set(metricName, tags, count == null ? Double.NaN : count.doubleValue());
        } catch (RuntimeException exception) {
            markUnavailable(metricName + tags, exception);
            set(metricName, tags, Double.NaN);
        }
    }

    private void resetStatuses(String metricName, String tagName, String[] statuses) {
        for (String status : statuses) {
            set(metricName, Tags.of(tagName, status), 0);
        }
    }

    private void set(String metricName, Tags tags, double value) {
        gauge(metricName, tags).set(value);
    }

    private AtomicReference<Double> gauge(String metricName, Tags tags) {
        String key = metricName + "|" + tags;
        return values.computeIfAbsent(key, ignored -> {
            AtomicReference<Double> reference = new AtomicReference<>(Double.NaN);
            Gauge.builder(metricName, reference, value -> {
                        Double current = value.get();
                        return current == null ? Double.NaN : current;
                    })
                    .tags(tags)
                    .register(meterRegistry);
            return reference;
        });
    }

    private void markUnavailable(String metricKey, RuntimeException exception) {
        if (warnedMetrics.add(metricKey)) {
            log.warn("Business monitoring metric unavailable: {} ({})", metricKey, exception.getMessage());
        }
    }
}
