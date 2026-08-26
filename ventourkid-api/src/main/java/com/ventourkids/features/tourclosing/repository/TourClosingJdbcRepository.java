package com.ventourkids.features.tourclosing.repository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * JDBC repository for tour closing service queries.
 * All SQL is copied verbatim from TourClosingService.
 */
@Repository
public class TourClosingJdbcRepository {

    private static final Logger log = LoggerFactory.getLogger(TourClosingJdbcRepository.class);

    private final JdbcTemplate jdbcTemplate;

    public TourClosingJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // =========================================================================
    // Dropoff / handover
    // =========================================================================

    public List<Map<String, Object>> findCompletedDropoffs(UUID operationPlanId) {
        try {
            return jdbcTemplate.query("""
                    SELECT DISTINCT ON (vj.operation_vehicle_id)
                           vj.operation_vehicle_id AS operation_vehicle_id,
                           oc.id AS dropoff_checkpoint_id,
                           oce.actor_account_id AS actor_account_id,
                           oce.occurred_at AS occurred_at
                    FROM operation_checkpoint_events oce
                    JOIN vehicle_journeys vj ON vj.id = oce.journey_id
                    JOIN operation_checkpoints oc ON oc.id = oce.checkpoint_id
                    WHERE vj.operation_plan_id = ?
                      AND oc.operation_plan_id = ?
                      AND UPPER(TRIM(oc.kind)) = 'DROPOFF'
                      AND UPPER(TRIM(oce.event_type)) IN ('DEPARTURE', 'DEPARTURE')
                    ORDER BY vj.operation_vehicle_id, oce.occurred_at DESC
                    """,
                    (rs, rowNum) -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("operationVehicleId", rs.getObject("operation_vehicle_id", UUID.class));
                        row.put("dropoffCheckpointId", rs.getObject("dropoff_checkpoint_id", UUID.class));
                        row.put("actorAccountId", rs.getObject("actor_account_id", UUID.class));
                        java.sql.Timestamp ts = rs.getTimestamp("occurred_at");
                        row.put("occurredAt", ts != null ? ts.toInstant() : null);
                        return row;
                    },
                    operationPlanId,
                    operationPlanId);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    /**
     * Returns one latest CLOSED DROPOFF attendance session per vehicle.
     * Returns empty when the attendance_sessions table has no operation_vehicle_id column
     * (caller should use {@link #findClosedDropoffSessionsBasic}).
     */
    public List<Map<String, Object>> findDropoffAttendanceSessions(UUID operationPlanId) {
        try {
            return jdbcTemplate.queryForList("""
                    SELECT DISTINCT ON (ov.id)
                           s.id AS session_id
                    FROM operation_vehicles ov
                    JOIN attendance_sessions s
                      ON s.tour_id = ov.operation_plan_id
                     AND s.operation_vehicle_id = ov.id
                     AND s.status = 'CLOSED'
                    JOIN operation_checkpoints oc
                      ON oc.id = s.operation_checkpoint_id
                     AND UPPER(TRIM(oc.kind)) = 'DROPOFF'
                    WHERE ov.operation_plan_id = ?
                    ORDER BY ov.id, s.closed_at DESC NULLS LAST, s.started_at DESC
                    """,
                    operationPlanId);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    /**
     * Aggregate attendance records for the given session IDs, grouped by lowercase final_status.
     */
    public List<Map<String, Object>> findAttendanceRecordsSummary(List<Object> sessionIds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return List.of();
        }
        String placeholders = sessionIds.stream().map(id -> "?").collect(Collectors.joining(","));
        return jdbcTemplate.queryForList("""
                SELECT LOWER(COALESCE(final_status, 'pending')) AS status,
                       COUNT(*)::int AS count
                FROM attendance_records
                WHERE session_id IN (%s)
                GROUP BY LOWER(COALESCE(final_status, 'pending'))
                """.formatted(placeholders),
                sessionIds.toArray());
    }

    // =========================================================================
    // Tour student counts
    // =========================================================================

    public int countActiveRosterStudents(UUID operationPlanId) {
        try {
            Integer count = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*)::int
                    FROM booking_roster_students
                    WHERE operation_plan_id = ?
                      AND UPPER(COALESCE(roster_status, 'ACTIVE')) = 'ACTIVE'
                    """,
                    Integer.class,
                    operationPlanId);
            return count != null ? count : 0;
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    public int countAssignedVehicleRosterStudents(UUID operationPlanId) {
        try {
            Integer count = jdbcTemplate.queryForObject("""
                    SELECT COUNT(DISTINCT ovr.roster_student_id)::int
                    FROM operation_vehicle_rosters ovr
                    WHERE ovr.operation_plan_id = ?
                      AND ovr.active = true
                    """,
                    Integer.class,
                    operationPlanId);
            return count != null ? count : 0;
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    /** Returns a row with expected_count and proposal_count from booking/proposal data. */
    public List<Map<String, Object>> findTourCountInfo(UUID operationPlanId) {
        try {
            return jdbcTemplate.queryForList("""
                    SELECT COALESCE(b.expected_student_count, 0) AS expected_count,
                           COALESCE(bv.number_of_students, 0) AS proposal_count
                    FROM operation_plans op
                    LEFT JOIN bookings b ON b.id = op.booking_id
                    LEFT JOIN LATERAL (
                        SELECT v.number_of_students
                        FROM booking_versions v
                        WHERE v.booking_id = b.id
                        ORDER BY CASE WHEN UPPER(TRIM(v.status::text)) = 'ACCEPTED' THEN 0 ELSE 1 END,
                                 v.version_no DESC NULLS LAST
                        LIMIT 1
                    ) bv ON true
                    WHERE op.id = ?
                    LIMIT 1
                    """,
                    operationPlanId);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    // =========================================================================
    // Closed dropoff sessions (schema-adaptive)
    // =========================================================================

    /**
     * One latest CLOSED session per vehicle (JOIN operation_vehicles), ordered to prefer DROPOFF.
     * Used when attendance_sessions.operation_vehicle_id exists.
     */
    public List<UUID> findClosedDropoffSessionsPerVehicle(UUID operationPlanId) {
        try {
            return jdbcTemplate.query("""
                    SELECT DISTINCT ON (ov.id)
                           s.id AS session_id
                    FROM operation_vehicles ov
                    JOIN attendance_sessions s
                      ON s.tour_id = ov.operation_plan_id
                     AND s.operation_vehicle_id = ov.id
                     AND s.status = 'CLOSED'
                    LEFT JOIN operation_checkpoints oc
                      ON oc.id = s.operation_checkpoint_id
                    WHERE ov.operation_plan_id = ?
                    ORDER BY ov.id,
                             CASE WHEN UPPER(TRIM(COALESCE(oc.kind, ''))) = 'DROPOFF' THEN 0 ELSE 1 END,
                             s.closed_at DESC NULLS LAST,
                             s.started_at DESC
                    """,
                    (rs, rowNum) -> rs.getObject("session_id", UUID.class),
                    operationPlanId);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    /**
     * One CLOSED DROPOFF session per vehicle using checkpoint kind filter.
     * Fallback when findClosedDropoffSessionsPerVehicle returns empty.
     */
    public List<UUID> findClosedDropoffSessionsByCheckpointDropoff(UUID operationPlanId) {
        try {
            return jdbcTemplate.query("""
                    SELECT DISTINCT ON (COALESCE(s.operation_vehicle_id::text, s.id::text))
                           s.id AS session_id
                    FROM attendance_sessions s
                    JOIN operation_checkpoints oc ON oc.id = s.operation_checkpoint_id
                    WHERE s.tour_id = ?
                      AND s.status = 'CLOSED'
                      AND UPPER(TRIM(oc.kind)) = 'DROPOFF'
                    ORDER BY COALESCE(s.operation_vehicle_id::text, s.id::text),
                             s.closed_at DESC NULLS LAST,
                             s.started_at DESC
                    """,
                    (rs, rowNum) -> rs.getObject("session_id", UUID.class),
                    operationPlanId);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    /**
     * All CLOSED DROPOFF sessions (no vehicle partitioning).
     * Used when operation_vehicle_id column does not exist on attendance_sessions.
     */
    public List<UUID> findClosedDropoffSessionsBasic(UUID operationPlanId) {
        try {
            return jdbcTemplate.query("""
                    SELECT s.id AS session_id
                    FROM attendance_sessions s
                    JOIN operation_checkpoints oc ON oc.id = s.operation_checkpoint_id
                    WHERE s.tour_id = ?
                      AND s.status = 'CLOSED'
                      AND UPPER(TRIM(oc.kind)) = 'DROPOFF'
                    ORDER BY s.closed_at DESC NULLS LAST, s.started_at DESC
                    """,
                    (rs, rowNum) -> rs.getObject("session_id", UUID.class),
                    operationPlanId);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    // =========================================================================
    // Schema introspection
    // =========================================================================

    public boolean hasAttendanceSessionVehicleColumn() {
        try {
            Boolean exists = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                      SELECT 1 FROM information_schema.columns
                      WHERE table_schema = 'public'
                        AND table_name = 'attendance_sessions'
                        AND column_name = 'operation_vehicle_id'
                    )
                    """,
                    Boolean.class);
            return Boolean.TRUE.equals(exists);
        } catch (RuntimeException ex) {
            return true;
        }
    }

    public boolean hasAttendanceRosterStudentColumn() {
        try {
            Boolean exists = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (
                      SELECT 1 FROM information_schema.columns
                      WHERE table_schema = 'public'
                        AND table_name = 'attendance_records'
                        AND column_name = 'roster_student_id'
                    )
                    """,
                    Boolean.class);
            return Boolean.TRUE.equals(exists);
        } catch (RuntimeException ex) {
            return true;
        }
    }

    // =========================================================================
    // Records fallback
    // =========================================================================

    /**
     * Aggregate distinct student counts by status across given session IDs.
     *
     * @param rosterCol column to count — either {@code roster_student_id} or {@code student_id}
     */
    public List<Map<String, Object>> findDropoffRecordsBySessionIds(String rosterCol, List<UUID> sessionIds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return List.of();
        }
        String placeholders = sessionIds.stream().map(id -> "?").collect(Collectors.joining(","));
        Object[] args = sessionIds.toArray();
        try {
            return jdbcTemplate.queryForList("""
                    SELECT LOWER(COALESCE(final_status, 'pending')) AS status,
                           COUNT(DISTINCT %1$s)::int AS count
                    FROM attendance_records
                    WHERE session_id IN (%2$s)
                    GROUP BY LOWER(COALESCE(final_status, 'pending'))
                    """.formatted(rosterCol, placeholders),
                    args);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    // =========================================================================
    // Attendance session checks
    // =========================================================================

    /**
     * Returns sessions that are NOT CLOSED — used by assertAllAttendanceSessionsClosed.
     */
    public List<Map<String, Object>> findOpenAttendanceSessions(UUID operationPlanId) {
        return jdbcTemplate.query("""
                SELECT id::text AS id, status
                FROM attendance_sessions
                WHERE tour_id = ? AND status <> 'CLOSED'
                ORDER BY created_at
                """,
                (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getString("id"));
                    row.put("status", rs.getString("status"));
                    return row;
                },
                operationPlanId);
    }

    public int countAttendanceSessions(UUID operationPlanId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM attendance_sessions WHERE tour_id = ?",
                Integer.class,
                operationPlanId);
        return count != null ? count : 0;
    }

    // =========================================================================
    // Report data
    // =========================================================================

    /**
     * Returns raw tour info rows (booking / school / proposal data) for report generation.
     */
    public List<Map<String, Object>> findTourReportBaseInfo(UUID operationPlanId) {
        try {
            return jdbcTemplate.query("""
                    SELECT op.planned_date::text AS planned_date,
                           s.name AS school_name,
                           tp.name AS package_name,
                           srp.full_name AS school_rep_name,
                           srp.position_title AS school_rep_title,
                           srp.contact_phone AS school_rep_phone,
                           srp.contact_email AS school_rep_email,
                           COALESCE(b.expected_student_count, 0) AS expected_student_count,
                           bv.number_of_students AS proposal_student_count,
                           bv.number_of_teachers AS proposal_teacher_count,
                           bv.number_of_parents AS proposal_parent_count,
                           bv.price_per_student AS price_per_student,
                           COALESCE(bv.price_per_teacher, 0) AS price_per_teacher,
                           COALESCE(bv.price_per_parent, 0) AS price_per_parent
                    FROM operation_plans op
                    LEFT JOIN bookings b ON b.id = op.booking_id
                    LEFT JOIN schools s ON s.id = b.school_id
                    LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                    LEFT JOIN user_profiles srp
                           ON srp.id = b.school_representative_profile_id
                          AND srp.role_type = 'SCHOOL_REP'
                    LEFT JOIN LATERAL (
                        SELECT v.number_of_students, v.number_of_teachers, v.number_of_parents,
                               v.price_per_student, v.price_per_teacher, v.price_per_parent
                        FROM booking_versions v
                        WHERE v.booking_id = b.id
                        ORDER BY CASE WHEN UPPER(TRIM(v.status::text)) = 'ACCEPTED' THEN 0 ELSE 1 END,
                                 v.version_no DESC NULLS LAST,
                                 v.created_at DESC NULLS LAST
                        LIMIT 1
                    ) bv ON true
                    WHERE op.id = ?
                    LIMIT 1
                    """,
                    (rs, rowNum) -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("plannedDate", rs.getString("planned_date"));
                        row.put("schoolName", rs.getString("school_name"));
                        row.put("tourPackageName", rs.getString("package_name"));
                        row.put("schoolRepName", rs.getString("school_rep_name"));
                        row.put("schoolRepTitle", rs.getString("school_rep_title"));
                        row.put("schoolRepPhone", rs.getString("school_rep_phone"));
                        row.put("schoolRepEmail", rs.getString("school_rep_email"));
                        row.put("expectedStudentCount", rs.getInt("expected_student_count"));
                        row.put("proposalStudentCount", intOrZero(rs, "proposal_student_count"));
                        row.put("proposalTeacherCount", intOrZero(rs, "proposal_teacher_count"));
                        row.put("proposalParentCount", intOrZero(rs, "proposal_parent_count"));
                        row.put("pricePerStudent", rs.getBigDecimal("price_per_student"));
                        row.put("pricePerTeacher", rs.getBigDecimal("price_per_teacher"));
                        row.put("pricePerParent", rs.getBigDecimal("price_per_parent"));
                        return row;
                    },
                    operationPlanId);
        } catch (RuntimeException ex) {
            log.warn("findTourReportBaseInfo failed for {}: {}", operationPlanId, ex.getMessage());
            return List.of();
        }
    }

    public List<Map<String, Object>> findCheckpointsForReport(UUID operationPlanId) {
        try {
            return jdbcTemplate.query("""
                    SELECT oc.id::text AS id,
                           oc.sort_order AS sort_order,
                           oc.kind AS kind,
                           oc.name AS name,
                           oc.planned_start AS planned_start,
                           MIN(CASE
                                   WHEN UPPER(TRIM(oce.event_type)) = 'ARRIVAL'
                                       THEN oce.occurred_at
                               END) AS arrived_at,
                           MIN(CASE
                                   WHEN UPPER(TRIM(oce.event_type)) IN ('DEPARTURE', 'DEPARTURE')
                                       THEN oce.occurred_at
                               END) AS confirmed_at,
                           COUNT(DISTINCT CASE
                                              WHEN UPPER(TRIM(oce.event_type)) IN ('DEPARTURE', 'DEPARTURE')
                                                  THEN vj.operation_vehicle_id
                               END) AS vehicles_confirmed
                    FROM operation_checkpoints oc
                    LEFT JOIN operation_checkpoint_events oce
                           ON oce.checkpoint_id = oc.id
                    LEFT JOIN vehicle_journeys vj
                           ON vj.id = oce.journey_id
                          AND vj.operation_plan_id = oc.operation_plan_id
                    WHERE oc.operation_plan_id = ?
                    GROUP BY oc.id, oc.sort_order, oc.kind, oc.name, oc.planned_start
                    ORDER BY oc.sort_order ASC, oc.name ASC
                    """,
                    (rs, rowNum) -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("id", rs.getString("id"));
                        row.put("sortOrder", rs.getInt("sort_order"));
                        row.put("kind", rs.getString("kind"));
                        row.put("name", rs.getString("name"));
                        java.sql.Timestamp planned = rs.getTimestamp("planned_start");
                        row.put("plannedStart", planned != null ? planned.toInstant().toString() : null);
                        java.sql.Timestamp arrived = rs.getTimestamp("arrived_at");
                        row.put("arrivedAt", arrived != null ? arrived.toInstant().toString() : null);
                        java.sql.Timestamp confirmed = rs.getTimestamp("confirmed_at");
                        row.put("confirmedAt", confirmed != null ? confirmed.toInstant().toString() : null);
                        if (arrived != null && confirmed != null) {
                            row.put("dwellMinutes", java.time.Duration.between(
                                    arrived.toInstant(), confirmed.toInstant()).toMinutes());
                        } else {
                            row.put("dwellMinutes", null);
                        }
                        row.put("vehiclesConfirmed", rs.getInt("vehicles_confirmed"));
                        return row;
                    },
                    operationPlanId);
        } catch (RuntimeException ex) {
            log.warn("findCheckpointsForReport failed for {}: {}", operationPlanId, ex.getMessage());
            return List.of();
        }
    }

    public List<UUID> findSessionTourIds(UUID sessionId) {
        return jdbcTemplate.query(
                "SELECT tour_id FROM attendance_sessions WHERE id = ?",
                (rs, rowNum) -> rs.getObject("tour_id", UUID.class),
                sessionId);
    }

    // =========================================================================
    // Private helpers
    // =========================================================================

    private static int intOrZero(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? 0 : value;
    }
}
