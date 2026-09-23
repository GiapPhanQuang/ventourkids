package com.ventourkids.features.attendance.repository;

import com.ventourkids.features.attendance.dto.ActiveAttendanceCheckpointResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceItineraryVehicleResponse;
import com.ventourkids.features.attendance.dto.ActiveAttendanceTourResponse;
import com.ventourkids.features.attendance.dto.AttendanceRecordResponse;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * All JdbcTemplate access for {@code AttendanceSessionService} lives here so the service
 * stays focused on orchestration (state machine, Kafka, decrypt, DTO composition).
 * SQL is kept verbatim from the pre-migration service to avoid behavior drift; schema
 * probes stay uncached (same as before) so field renames still resolve on the fly.
 */
@Repository
public class AttendanceSessionJdbcRepository {

    public static final String GUIDE_TOUR_SELECT = """
                SELECT
                    op.id AS tour_id,
                    COALESCE(tp.name, 'Booking ' || left(b.id::text, 8)) AS tour_name,
                    b.status AS booking_status,
                    op.status AS operation_plan_status,
                    tcc.status AS closing_checklist_status,
                    CASE
                        WHEN op.status = 'COMPLETED' THEN op.updated_at
                        ELSE tcc.completed_at
                    END AS completed_at,
                    b.desired_tour_date,
                    COALESCE(b.school_id, srp.school_id) AS school_id,
                    s.name AS school_name,
                    count(DISTINCT brs.id)::int AS roster_count
                FROM operation_plans op
                JOIN bookings b
                    ON b.id = op.booking_id
                LEFT JOIN user_profiles srp
                    ON srp.id = b.school_representative_profile_id
                LEFT JOIN schools s
                    ON s.id = COALESCE(b.school_id, srp.school_id)
                LEFT JOIN tour_packages tp
                    ON tp.id = b.tour_package_id
                LEFT JOIN tour_closing_checklists tcc
                    ON tcc.operation_plan_id = op.id
                LEFT JOIN booking_roster_students brs
                    ON brs.operation_plan_id = op.id
                   AND brs.roster_status IN ('ACTIVE', 'ANONYMIZED')
                """;

    public static final String GUIDE_ASSIGNMENT_FILTER = """
                  AND (
                      EXISTS (
                          SELECT 1
                          FROM user_profiles guide
                          JOIN operation_vehicles ov
                            ON ov.tour_guide_profile_id = guide.id
                           AND ov.operation_plan_id = op.id
                          WHERE guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying bra
                          JOIN user_profiles guide
                            ON guide.id = bra.user_profile_id
                          WHERE bra.operation_plan_id = op.id
                            AND bra.participant_role = 'TOUR_GUIDE'
                            AND bra.roster_status = 'ACTIVE'
                            AND bra.operation_vehicle_id IS NOT NULL
                            AND guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM jsonb_array_elements(COALESCE(op.staff, '[]'::jsonb)) staff_entry
                          WHERE (NULLIF(staff_entry->>'accountId', ''))::uuid = ?
                            AND COALESCE((staff_entry->>'active')::boolean, true)
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying accompanying
                          WHERE accompanying.operation_plan_id = op.id
                            AND accompanying.account_id = ?
                            AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                            AND accompanying.roster_status = 'ACTIVE'
                      )
                  )
                """;

    public static final String SCHOOL_ASSIGNMENT_FILTER = """
                  AND EXISTS (
                      SELECT 1
                      FROM user_profiles actor_srp
                      WHERE actor_srp.account_id = ?
                        AND actor_srp.role_type = 'SCHOOL_REP'
                        AND actor_srp.school_id = COALESCE(b.school_id, srp.school_id)
                  )
                """;

    public static final String GUIDE_TOUR_GROUP_BY = """
                GROUP BY op.id, b.id, tp.name, b.status, op.status, tcc.status, tcc.completed_at,
                         op.updated_at, b.desired_tour_date, COALESCE(b.school_id, srp.school_id), s.name
                """;

    private final JdbcTemplate jdbcTemplate;

    public AttendanceSessionJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // ---------------------------------------------------------------------
    // Schema probes (keep uncached — behavior identical to original service).
    // ---------------------------------------------------------------------

    public boolean hasAttendanceSessionVehicleColumn() {
        return hasColumn("public", "attendance_sessions", "operation_vehicle_id");
    }

    public boolean hasAttendanceSessionNameColumn() {
        return hasColumn("public", "attendance_sessions", "session_name");
    }

    public boolean hasAttendanceSessionPlanItemColumn() {
        return hasColumn("public", "attendance_sessions", "operation_plan_item_id");
    }

    public boolean hasAttendanceRecordCheckpointColumn() {
        return hasColumn("public", "attendance_records", "checkpoint_id");
    }

    public String attendanceRecordStudentColumn() {
        return hasColumn("public", "attendance_records", "roster_student_id")
                ? "roster_student_id"
                : "student_id";
    }

    public String rosterGroupColumn() {
        if (hasColumn("public", "booking_roster_students", "operation_group_id")) {
            return "operation_group_id";
        }
        if (hasColumn("public", "booking_roster_students", "class_id")) {
            return "class_id";
        }
        return null;
    }

    public String attendanceRecordConflictTarget(String studentColumn) {
        if (hasAttendanceRecordCheckpointColumn()) {
            return "(session_id, checkpoint_id, %s)".formatted(studentColumn);
        }
        return "(session_id, %s)".formatted(studentColumn);
    }

    private boolean hasColumn(String schema, String table, String column) {
        Boolean exists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.columns
                    WHERE table_schema = ?
                      AND table_name = ?
                      AND column_name = ?
                )
                """,
                Boolean.class,
                schema,
                table,
                column);
        return Boolean.TRUE.equals(exists);
    }

    // ---------------------------------------------------------------------
    // Guide tour dashboards.
    // ---------------------------------------------------------------------

    public List<ActiveAttendanceTourResponse> findActiveGuideTours(
            UUID actorId, boolean isSchoolRep, boolean staffOverride) {
        String assignmentFilter = assignmentFilterFor(isSchoolRep, staffOverride);
        Object[] args = assignmentArgs(actorId, isSchoolRep, staffOverride);
        return queryGuideTours("""
                WHERE op.status <> 'CANCELLED'
                  AND op.status <> 'COMPLETED'
                  AND (
                      b.status = 'ONGOING'
                      OR op.status = 'IN_PROGRESS'
                      OR (
                          b.status = 'CONFIRMED'
                          AND b.desired_tour_date = current_date
                      )
                  )
                """ + assignmentFilter + GUIDE_TOUR_GROUP_BY + """
                ORDER BY
                    b.desired_tour_date ASC,
                    tour_name ASC
                """,
                args);
    }

    public List<ActiveAttendanceTourResponse> findUpcomingGuideTours(
            UUID actorId, int windowDays, boolean isSchoolRep, boolean staffOverride) {
        String assignmentFilter = assignmentFilterFor(isSchoolRep, staffOverride);
        Object[] assignmentArgs = assignmentArgs(actorId, isSchoolRep, staffOverride);
        Object[] args = new Object[1 + assignmentArgs.length];
        args[0] = windowDays;
        System.arraycopy(assignmentArgs, 0, args, 1, assignmentArgs.length);
        return queryGuideTours("""
                WHERE op.status = 'READY'
                  AND b.status = 'CONFIRMED'
                  AND b.desired_tour_date > current_date
                  AND b.desired_tour_date <= current_date + ?
                """ + assignmentFilter + GUIDE_TOUR_GROUP_BY + """
                ORDER BY b.desired_tour_date ASC, tour_name ASC
                """,
                args);
    }

    public List<ActiveAttendanceTourResponse> findHistoricalGuideTours(
            UUID actorId, int windowDays, boolean isSchoolRep, boolean staffOverride) {
        String assignmentFilter = assignmentFilterFor(isSchoolRep, staffOverride);
        Object[] assignmentArgs = assignmentArgs(actorId, isSchoolRep, staffOverride);
        Object[] args = new Object[1 + assignmentArgs.length];
        args[0] = windowDays;
        System.arraycopy(assignmentArgs, 0, args, 1, assignmentArgs.length);
        return queryGuideTours("""
                WHERE op.status = 'COMPLETED'
                  AND op.updated_at >= now() - make_interval(days => ?)
                """ + assignmentFilter + GUIDE_TOUR_GROUP_BY + """
                ORDER BY op.updated_at DESC, tour_name ASC
                """,
                args);
    }

    /**
     * Tour meta lookup for history APIs — {@code staffOverride} bypasses assignment checks.
     */
    public List<ActiveAttendanceTourResponse> loadGuideTourMeta(
            UUID actorId, UUID tourId, boolean staffOverride, boolean isSchoolRep) {
        if (staffOverride) {
            return jdbcTemplate.query(
                    GUIDE_TOUR_SELECT + " WHERE op.id = ? " + GUIDE_TOUR_GROUP_BY,
                    (rs, rowNum) -> mapGuideTourRow(rs),
                    tourId);
        }
        if (isSchoolRep) {
            return jdbcTemplate.query(
                    GUIDE_TOUR_SELECT + " WHERE op.id = ? " + SCHOOL_ASSIGNMENT_FILTER + GUIDE_TOUR_GROUP_BY,
                    (rs, rowNum) -> mapGuideTourRow(rs),
                    tourId,
                    actorId);
        }
        return jdbcTemplate.query(
                GUIDE_TOUR_SELECT + " WHERE op.id = ? " + GUIDE_ASSIGNMENT_FILTER + GUIDE_TOUR_GROUP_BY,
                (rs, rowNum) -> mapGuideTourRow(rs),
                tourId,
                actorId,
                actorId,
                actorId,
                actorId);
    }

    private String assignmentFilterFor(boolean isSchoolRep, boolean staffOverride) {
        if (staffOverride) {
            return "";
        }
        return isSchoolRep ? SCHOOL_ASSIGNMENT_FILTER : GUIDE_ASSIGNMENT_FILTER;
    }

    private Object[] assignmentArgs(UUID actorId, boolean isSchoolRep, boolean staffOverride) {
        if (staffOverride) {
            return new Object[0];
        }
        if (isSchoolRep) {
            return new Object[]{actorId};
        }
        return new Object[]{actorId, actorId, actorId, actorId};
    }

    private List<ActiveAttendanceTourResponse> queryGuideTours(String whereAndOrder, Object... args) {
        return jdbcTemplate.query(
                GUIDE_TOUR_SELECT + whereAndOrder,
                (rs, rowNum) -> mapGuideTourRow(rs),
                args);
    }

    private static ActiveAttendanceTourResponse mapGuideTourRow(ResultSet rs) throws SQLException {
        String bookingStatus = rs.getString("booking_status");
        String planStatus = rs.getString("operation_plan_status");
        String closingStatus = rs.getString("closing_checklist_status");
        Instant completedAt = rs.getTimestamp("completed_at") != null
                ? rs.getTimestamp("completed_at").toInstant()
                : null;
        return new ActiveAttendanceTourResponse(
                rs.getObject("tour_id", UUID.class),
                rs.getString("tour_name"),
                resolveDisplayTourStatus(bookingStatus, planStatus, closingStatus),
                rs.getObject("desired_tour_date", LocalDate.class),
                rs.getObject("school_id", UUID.class),
                rs.getString("school_name"),
                rs.getInt("roster_count"),
                bookingStatus,
                planStatus,
                closingStatus,
                completedAt);
    }

    /**
     * Prefer closing checklist / operation plan over booking status so HDV chips
     * do not stay on CONFIRMED while the tour is already running or completed.
     */
    public static String resolveDisplayTourStatus(String bookingStatus, String planStatus, String closingStatus) {
        if ("COMPLETED".equalsIgnoreCase(planStatus) || "COMPLETED".equalsIgnoreCase(closingStatus)) {
            return "COMPLETED";
        }
        if ("READY_TO_COMPLETE".equalsIgnoreCase(closingStatus)) {
            return "READY_TO_COMPLETE";
        }
        if (planStatus != null && !planStatus.isBlank()) {
            String plan = planStatus.trim().toUpperCase();
            if ("IN_PROGRESS".equals(plan) || "READY".equals(plan) || "APPROVED".equals(plan)
                    || "PLANNING".equals(plan) || "DRAFT".equals(plan)) {
                return plan;
            }
        }
        return bookingStatus != null && !bookingStatus.isBlank() ? bookingStatus.trim().toUpperCase() : "UNKNOWN";
    }

    // ---------------------------------------------------------------------
    // Active tour students (encrypted names — service decrypts).
    // ---------------------------------------------------------------------

    public List<ActiveTourStudentRow> findActiveTourStudents(UUID tourId, List<UUID> vehicleFilters) {
        String groupColumn = rosterGroupColumn();
        String groupSelect = groupColumn == null
                ? "NULL::uuid AS class_id"
                : "brs.%s AS class_id".formatted(groupColumn);

        String vehicleJoin = vehicleFilters.isEmpty()
                ? """
                LEFT JOIN operation_vehicle_rosters ovr
                    ON ovr.roster_student_id = brs.id
                   AND ovr.active = true
                """
                : """
                JOIN operation_vehicle_rosters ovr
                    ON ovr.roster_student_id = brs.id
                   AND ovr.active = true
                """;

        String vehicleClause = vehicleFilters.isEmpty()
                ? ""
                : " AND ovr.operation_vehicle_id IN (%s)".formatted(
                        vehicleFilters.stream()
                                .map(id -> "?")
                                .collect(Collectors.joining(", ")));

        List<Object> args = new ArrayList<>();
        args.add(tourId);
        args.addAll(vehicleFilters);

        return jdbcTemplate.query("""
                SELECT DISTINCT
                    brs.id AS roster_student_id,
                    brs.student_code_hash AS student_code,
                    brs.full_name_encrypted,
                    brs.full_name_masked,
                    brs.row_number,
                    NULL::date AS date_of_birth,
                    brs.gender,
                    %s,
                    brs.class_name,
                    ovr.operation_vehicle_id,
                    CASE
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                             AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                            THEN TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label)
                        ELSE COALESCE(NULLIF(TRIM(ov.vehicle_type), ''), 'Xe')
                    END AS vehicle_label
                FROM booking_roster_students brs
                %s
                LEFT JOIN operation_vehicles ov ON ov.id = ovr.operation_vehicle_id
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  %s
                ORDER BY brs.class_name, brs.row_number
                """.formatted(groupSelect, vehicleJoin, vehicleClause),
                (rs, rowNum) -> new ActiveTourStudentRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("student_code"),
                        rs.getString("full_name_encrypted"),
                        rs.getString("full_name_masked"),
                        (Integer) rs.getObject("row_number"),
                        rs.getObject("date_of_birth", LocalDate.class),
                        rs.getString("gender"),
                        rs.getObject("class_id", UUID.class),
                        rs.getString("class_name"),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label")),
                args.toArray());
    }

    // ---------------------------------------------------------------------
    // Active tour checkpoints & itinerary.
    // ---------------------------------------------------------------------

    public List<ActiveAttendanceCheckpointResponse> findActiveTourCheckpoints(UUID tourId) {
        return jdbcTemplate.query("""
                SELECT
                    i.id AS plan_item_id,
                    oc.id AS checkpoint_id,
                    i.title AS name,
                    i.sort_order,
                    oc.kind,
                    i.planned_start,
                    i.planned_end
                FROM operation_plan_items i
                JOIN operation_checkpoints oc ON oc.id = i.anchor_checkpoint_id
                WHERE i.operation_plan_id = ?
                  AND i.item_kind = 'ATTENDANCE'
                ORDER BY i.sort_order ASC, i.title ASC
                """,
                (rs, rowNum) -> new ActiveAttendanceCheckpointResponse(
                        rs.getObject("plan_item_id", UUID.class),
                        rs.getObject("checkpoint_id", UUID.class),
                        rs.getString("name"),
                        rs.getInt("sort_order"),
                        rs.getString("kind"),
                        rs.getTimestamp("planned_start") == null
                                ? null
                                : rs.getTimestamp("planned_start").toInstant(),
                        rs.getTimestamp("planned_end") == null
                                ? null
                                : rs.getTimestamp("planned_end").toInstant()),
                tourId);
    }

    public List<ActiveAttendanceItineraryVehicleResponse> findItineraryVehicles(UUID actorId, UUID tourId) {
        return jdbcTemplate.query("""
                SELECT ov.id,
                       CASE
                       WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                            AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                           THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                       WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                           THEN TRIM(ov.plate_number)
                       WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                           THEN TRIM(ov.external_label)
                       ELSE COALESCE(NULLIF(TRIM(ov.vehicle_type), ''), 'Xe')
                   END AS label
                FROM operation_vehicles ov
                WHERE ov.operation_plan_id = ?
                  AND (
                      EXISTS (
                          SELECT 1
                          FROM user_profiles guide
                          WHERE guide.id = ov.tour_guide_profile_id
                            AND guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying bra
                          LEFT JOIN user_profiles guide
                            ON guide.id = bra.user_profile_id
                          WHERE bra.operation_plan_id = ov.operation_plan_id
                            AND bra.operation_vehicle_id = ov.id
                            AND bra.participant_role = 'TOUR_GUIDE'
                            AND bra.roster_status = 'ACTIVE'
                            AND (
                                bra.account_id = ?
                                OR (
                                    guide.account_id = ?
                                    AND guide.role_type = 'TOUR_GUIDE'
                                    AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                                )
                            )
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying accompanying
                          WHERE accompanying.operation_plan_id = ov.operation_plan_id
                            AND accompanying.operation_vehicle_id = ov.id
                            AND accompanying.account_id = ?
                            AND accompanying.participant_role IN (
                                'TEACHER', 'HOMEROOM_TEACHER', 'ACCOMPANYING_PARENT')
                            AND accompanying.roster_status = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM trip_field_grants tfg
                          WHERE tfg.operation_plan_id = ov.operation_plan_id
                            AND tfg.operation_vehicle_id = ov.id
                            AND tfg.account_id = ?
                            AND tfg.status = 'ACTIVE'
                            AND tfg.participant_role IN (
                                'TEACHER', 'HOMEROOM_TEACHER', 'ACCOMPANYING_PARENT')
                            AND (tfg.expires_at IS NULL OR tfg.expires_at > now())
                      )
                  )
                ORDER BY ov.created_at ASC
                """,
                (rs, rowNum) -> new ActiveAttendanceItineraryVehicleResponse(
                        rs.getObject("id", UUID.class),
                        rs.getString("label")),
                tourId,
                actorId,
                actorId,
                actorId,
                actorId,
                actorId);
    }

    public List<ItineraryCheckpointRow> findItineraryCheckpoints(UUID tourId) {
        return jdbcTemplate.query("""
                SELECT
                    oc.id,
                    oc.sort_order,
                    oc.kind,
                    oc.activity_id,
                    oc.name,
                    oc.planned_start,
                    act.name AS activity_name,
                    dest.destination_name AS destination_name,
                    dest.id AS destination_id
                FROM operation_checkpoints oc
                LEFT JOIN activity_templates act ON act.id = oc.activity_id
                LEFT JOIN destinations dest ON dest.id = act.destination_id
                WHERE oc.operation_plan_id = ?
                ORDER BY oc.sort_order ASC, oc.name ASC
                """,
                (rs, rowNum) -> new ItineraryCheckpointRow(
                        rs.getObject("id", UUID.class),
                        rs.getInt("sort_order"),
                        rs.getString("kind"),
                        rs.getObject("activity_id", UUID.class),
                        rs.getString("name"),
                        rs.getTimestamp("planned_start") == null
                                ? null
                                : rs.getTimestamp("planned_start").toInstant(),
                        rs.getString("activity_name"),
                        rs.getString("destination_name"),
                        rs.getObject("destination_id", UUID.class)),
                tourId);
    }

    public List<ItineraryItemRow> findItineraryItems(UUID tourId, List<UUID> myVehicleIds) {
        String vehicleFilter = myVehicleIds.isEmpty()
                ? "AND i.operation_vehicle_id IS NULL"
                : """
                  AND (
                      i.operation_vehicle_id IS NULL
                      OR i.operation_vehicle_id IN (%s)
                  )
                  """.formatted(myVehicleIds.stream().map(id -> "?").collect(Collectors.joining(", ")));

        List<Object> args = new ArrayList<>();
        args.add(tourId);
        args.addAll(myVehicleIds);

        return jdbcTemplate.query("""
                SELECT
                    i.id AS plan_item_id,
                    i.item_kind,
                    i.anchor_checkpoint_id AS checkpoint_id,
                    oc.name AS checkpoint_name,
                    oc.kind AS checkpoint_kind,
                    i.operation_vehicle_id,
                    CASE
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                             AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                            THEN TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label)
                        ELSE COALESCE(NULLIF(TRIM(ov.vehicle_type), ''), 'Xe')
                    END AS vehicle_label,
                    i.title,
                    i.required,
                    i.planned_start,
                    i.planned_end,
                    i.sort_order,
                    COALESCE(i.activity_id, oc.activity_id) AS activity_id,
                    COALESCE(act.name, act_anchor.name) AS activity_name,
                    COALESCE(dest.destination_name, dest_anchor.destination_name) AS destination_name,
                    NULLIF(TRIM(i.attendance_config->>'legType'), '') AS leg_type
                FROM operation_plan_items i
                LEFT JOIN operation_checkpoints oc ON oc.id = i.anchor_checkpoint_id
                LEFT JOIN operation_vehicles ov ON ov.id = i.operation_vehicle_id
                LEFT JOIN activity_templates act ON act.id = i.activity_id
                LEFT JOIN destinations dest ON dest.id = act.destination_id
                LEFT JOIN activity_templates act_anchor ON act_anchor.id = oc.activity_id
                LEFT JOIN destinations dest_anchor ON dest_anchor.id = act_anchor.destination_id
                WHERE i.operation_plan_id = ?
                %s
                ORDER BY i.planned_start ASC NULLS LAST, i.sort_order ASC, i.title ASC
                """.formatted(vehicleFilter),
                (rs, rowNum) -> new ItineraryItemRow(
                        rs.getObject("plan_item_id", UUID.class),
                        rs.getString("item_kind"),
                        rs.getObject("checkpoint_id", UUID.class),
                        rs.getString("checkpoint_name"),
                        rs.getString("checkpoint_kind"),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label"),
                        rs.getString("title"),
                        rs.getBoolean("required"),
                        rs.getTimestamp("planned_start") == null
                                ? null
                                : rs.getTimestamp("planned_start").toInstant(),
                        rs.getTimestamp("planned_end") == null
                                ? null
                                : rs.getTimestamp("planned_end").toInstant(),
                        rs.getInt("sort_order"),
                        rs.getObject("activity_id", UUID.class),
                        rs.getString("activity_name"),
                        rs.getString("destination_name"),
                        rs.getString("leg_type")),
                args.toArray());
    }

    // ---------------------------------------------------------------------
    // Active tour sessions.
    // ---------------------------------------------------------------------

    public List<ActiveSessionRow> findActiveTourSessions(UUID tourId) {
        String sessionNameSelect = hasAttendanceSessionNameColumn()
                ? "s.session_name"
                : "NULL::text";
        String planItemSelect = hasAttendanceSessionPlanItemColumn()
                ? "s.operation_plan_item_id"
                : "NULL::uuid";
        // Exposed so the mobile client can tell whether an OPEN session it finds for this
        // checkpoint actually belongs to the vehicle it currently has selected before silently
        // reusing it as "the" active session — see FaceVectorService.resolveOperationVehicleIdForSession
        // for the same source column used server-side during face-attendance capture.
        String vehicleSelect = hasAttendanceSessionVehicleColumn()
                ? "s.operation_vehicle_id"
                : "NULL::uuid";
        return jdbcTemplate.query("""
                SELECT
                    s.id AS session_id,
                    s.operation_checkpoint_id AS checkpoint_id,
                    %s AS plan_item_id,
                    %s AS operation_vehicle_id,
                    %s AS session_name,
                    s.session_type,
                    s.status,
                    s.started_at,
                    s.closed_at
                FROM attendance_sessions s
                WHERE s.tour_id = ?
                ORDER BY s.started_at DESC
                """.formatted(planItemSelect, vehicleSelect, sessionNameSelect),
                (rs, rowNum) -> {
                    Timestamp startedAt = rs.getTimestamp("started_at");
                    Timestamp closedAt = rs.getTimestamp("closed_at");
                    return new ActiveSessionRow(
                            rs.getObject("session_id", UUID.class),
                            rs.getObject("checkpoint_id", UUID.class),
                            rs.getObject("plan_item_id", UUID.class),
                            rs.getObject("operation_vehicle_id", UUID.class),
                            rs.getString("session_name"),
                            rs.getString("session_type"),
                            rs.getString("status"),
                            startedAt == null ? null : startedAt.toInstant(),
                            closedAt == null ? null : closedAt.toInstant());
                },
                tourId);
    }

    // ---------------------------------------------------------------------
    // Attendance history (used by getTourAttendanceHistory).
    // ---------------------------------------------------------------------

    public List<HistoryActivityRow> loadHistoryActivities(UUID tourId) {
        String planItemExists = hasAttendanceSessionPlanItemColumn()
                ? """
                  OR EXISTS (
                      SELECT 1 FROM attendance_sessions s
                      WHERE s.operation_plan_item_id = i.id
                  )
                  """
                : "";
        return jdbcTemplate.query("""
                SELECT
                    i.id AS plan_item_id,
                    i.item_kind,
                    i.anchor_checkpoint_id AS checkpoint_id,
                    oc.name AS checkpoint_name,
                    oc.kind AS checkpoint_kind,
                    i.operation_vehicle_id,
                    CASE
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                             AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                            THEN TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label)
                        ELSE COALESCE(NULLIF(TRIM(ov.vehicle_type), ''), 'Xe')
                    END AS vehicle_label,
                    i.title,
                    i.planned_start,
                    i.planned_end,
                    i.sort_order,
                    COALESCE(act.name, act_anchor.name) AS activity_name,
                    COALESCE(dest.destination_name, dest_anchor.destination_name) AS destination_name,
                    NULLIF(TRIM(i.attendance_config->>'legType'), '') AS leg_type
                FROM operation_plan_items i
                LEFT JOIN operation_checkpoints oc ON oc.id = i.anchor_checkpoint_id
                LEFT JOIN operation_vehicles ov ON ov.id = i.operation_vehicle_id
                LEFT JOIN activity_templates act ON act.id = i.activity_id
                LEFT JOIN destinations dest ON dest.id = act.destination_id
                LEFT JOIN activity_templates act_anchor ON act_anchor.id = oc.activity_id
                LEFT JOIN destinations dest_anchor ON dest_anchor.id = act_anchor.destination_id
                WHERE i.operation_plan_id = ?
                  AND (
                      i.item_kind = 'ATTENDANCE'
                      %s
                  )
                ORDER BY i.planned_start ASC NULLS LAST, i.sort_order ASC, i.title ASC
                """.formatted(planItemExists),
                (rs, rowNum) -> new HistoryActivityRow(
                        rs.getObject("plan_item_id", UUID.class),
                        rs.getObject("checkpoint_id", UUID.class),
                        rs.getString("title"),
                        rs.getString("activity_name"),
                        rs.getString("destination_name"),
                        rs.getString("checkpoint_name"),
                        rs.getString("checkpoint_kind"),
                        rs.getString("item_kind"),
                        rs.getString("leg_type"),
                        toInstant(rs.getTimestamp("planned_start")),
                        toInstant(rs.getTimestamp("planned_end")),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label")),
                tourId);
    }

    public List<HistorySessionRow> loadHistorySessions(UUID tourId) {
        String sessionNameSelect = hasAttendanceSessionNameColumn() ? "s.session_name" : "NULL::text";
        String planItemSelect = hasAttendanceSessionPlanItemColumn()
                ? "s.operation_plan_item_id"
                : "NULL::uuid";
        String vehicleSelect = hasAttendanceSessionVehicleColumn()
                ? "s.operation_vehicle_id"
                : "NULL::uuid";
        return jdbcTemplate.query("""
                SELECT
                    s.id AS session_id,
                    s.operation_checkpoint_id AS checkpoint_id,
                    %s AS plan_item_id,
                    %s AS operation_vehicle_id,
                    %s AS session_name,
                    s.session_type,
                    s.status,
                    s.started_at,
                    s.closed_at,
                    starter.full_name AS started_by_name
                FROM attendance_sessions s
                LEFT JOIN accounts starter ON starter.id = s.started_by
                WHERE s.tour_id = ?
                ORDER BY s.started_at DESC
                """.formatted(planItemSelect, vehicleSelect, sessionNameSelect),
                (rs, rowNum) -> new HistorySessionRow(
                        rs.getObject("session_id", UUID.class),
                        rs.getObject("checkpoint_id", UUID.class),
                        rs.getObject("plan_item_id", UUID.class),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("session_name"),
                        rs.getString("session_type"),
                        rs.getString("status"),
                        toInstant(rs.getTimestamp("started_at")),
                        toInstant(rs.getTimestamp("closed_at")),
                        rs.getString("started_by_name")),
                tourId);
    }

    public List<HistoryStudentRow> loadHistoryRoster(UUID tourId) {
        String groupColumn = rosterGroupColumn();
        String groupSelect = groupColumn == null
                ? "NULL::uuid AS class_id"
                : "brs.%s AS class_id".formatted(groupColumn);
        return jdbcTemplate.query("""
                SELECT DISTINCT
                    brs.id AS roster_student_id,
                    brs.student_code_hash AS student_code,
                    brs.full_name_encrypted,
                    brs.full_name_masked,
                    brs.row_number,
                    brs.gender,
                    %s,
                    brs.class_name,
                    ovr.operation_vehicle_id,
                    CASE
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                             AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                            THEN TRIM(ov.plate_number)
                        WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                            THEN TRIM(ov.external_label)
                        ELSE COALESCE(NULLIF(TRIM(ov.vehicle_type), ''), 'Xe')
                    END AS vehicle_label
                FROM booking_roster_students brs
                LEFT JOIN operation_vehicle_rosters ovr
                    ON ovr.roster_student_id = brs.id
                   AND ovr.active = true
                LEFT JOIN operation_vehicles ov ON ov.id = ovr.operation_vehicle_id
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status IN ('ACTIVE', 'ANONYMIZED')
                ORDER BY brs.class_name, brs.row_number
                """.formatted(groupSelect),
                (rs, rowNum) -> new HistoryStudentRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("student_code"),
                        rs.getString("full_name_encrypted"),
                        rs.getString("full_name_masked"),
                        (Integer) rs.getObject("row_number"),
                        rs.getString("class_name"),
                        rs.getString("gender"),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label")),
                tourId);
    }

    public List<HistoryRecordRow> loadHistoryRecords(UUID tourId) {
        String studentColumn = attendanceRecordStudentColumn();
        String sessionNameSelect = hasAttendanceSessionNameColumn() ? "s.session_name" : "NULL::text";
        return jdbcTemplate.query("""
                SELECT
                    r.session_id,
                    r.%1$s AS roster_student_id,
                    r.final_status,
                    r.method,
                    r.confidence,
                    COALESCE(r.recorded_at, r.updated_at, r.created_at) AS recorded_at,
                    r.overridden_at,
                    r.override_reason,
                    COALESCE(r.overridden_by, s.started_by) AS marked_by_account_id,
                    COALESCE(marker.full_name, starter.full_name) AS marked_by_name,
                    %2$s AS session_name
                FROM attendance_records r
                JOIN attendance_sessions s ON s.id = r.session_id
                LEFT JOIN accounts marker ON marker.id = r.overridden_by
                LEFT JOIN accounts starter ON starter.id = s.started_by
                WHERE s.tour_id = ?
                """.formatted(studentColumn, sessionNameSelect),
                (rs, rowNum) -> new HistoryRecordRow(
                        rs.getObject("session_id", UUID.class),
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("final_status"),
                        rs.getString("method"),
                        rs.getBigDecimal("confidence"),
                        toInstant(rs.getTimestamp("recorded_at")),
                        toInstant(rs.getTimestamp("overridden_at")),
                        rs.getString("override_reason"),
                        rs.getObject("marked_by_account_id", UUID.class),
                        rs.getString("marked_by_name"),
                        rs.getString("session_name")),
                tourId);
    }

    // ---------------------------------------------------------------------
    // Start-session helpers.
    // ---------------------------------------------------------------------

    public PlannedAttendanceItem findPlannedAttendanceItemById(UUID planItemId) {
        try {
            return jdbcTemplate.queryForObject("""
                    SELECT id, operation_plan_id, anchor_checkpoint_id, planned_start, planned_end
                    FROM operation_plan_items
                    WHERE id = ? AND item_kind = 'ATTENDANCE'
                    """, this::mapPlannedAttendanceItem, planItemId);
        } catch (EmptyResultDataAccessException ignored) {
            return null;
        }
    }

    public PlannedAttendanceItem findPlannedAttendanceItemByTourAndCheckpoint(
            UUID tourId, UUID checkpointId, UUID operationVehicleId) {
        List<PlannedAttendanceItem> matches = jdbcTemplate.query("""
                SELECT id, operation_plan_id, anchor_checkpoint_id, planned_start, planned_end
                FROM operation_plan_items
                WHERE operation_plan_id = ?
                  AND anchor_checkpoint_id = ?
                  AND item_kind = 'ATTENDANCE'
                  AND (
                      ?::uuid IS NULL
                      OR operation_vehicle_id IS NULL
                      OR operation_vehicle_id = ?
                  )
                ORDER BY
                  CASE WHEN operation_vehicle_id = ? THEN 0
                       WHEN operation_vehicle_id IS NULL THEN 1
                       ELSE 2 END,
                  ABS(EXTRACT(EPOCH FROM (COALESCE(planned_start, now()) - now()))) ASC,
                  sort_order ASC
                LIMIT 1
                """,
                this::mapPlannedAttendanceItem,
                tourId,
                checkpointId,
                operationVehicleId,
                operationVehicleId,
                operationVehicleId);
        return matches.isEmpty() ? null : matches.get(0);
    }

    private PlannedAttendanceItem mapPlannedAttendanceItem(ResultSet rs, int rowNum) throws SQLException {
        return new PlannedAttendanceItem(
                rs.getObject("id", UUID.class),
                rs.getObject("operation_plan_id", UUID.class),
                rs.getObject("anchor_checkpoint_id", UUID.class),
                rs.getTimestamp("planned_start") == null
                        ? null : rs.getTimestamp("planned_start").toInstant(),
                rs.getTimestamp("planned_end") == null
                        ? null : rs.getTimestamp("planned_end").toInstant());
    }

    public String findOperationPlanStatus(UUID operationPlanId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM operation_plans WHERE id = ?", String.class, operationPlanId);
    }

    public String findCheckpointKind(UUID checkpointId) {
        return jdbcTemplate.queryForObject(
                "SELECT kind FROM operation_checkpoints WHERE id = ?", String.class, checkpointId);
    }

    /**
     * Count required VEHICLE_INSPECTION items for the checkpoint/vehicle whose
     * {@code vehicle_inspection_config.confirmations} still lacks an entry for
     * {@code operationVehicleId} or {@code "ALL"} — used to block PICKUP attendance
     * until the teacher has signed off the bus.
     */
    public int countUnconfirmedVehicleInspections(
            UUID operationPlanId, UUID checkpointId, UUID operationVehicleId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_plan_items i
                WHERE i.operation_plan_id = ?
                  AND i.anchor_checkpoint_id = ?
                  AND i.item_kind = 'VEHICLE_INSPECTION'
                  AND i.required = true
                  AND (i.operation_vehicle_id IS NULL OR i.operation_vehicle_id = ?)
                  AND NOT (
                      jsonb_exists(coalesce(i.vehicle_inspection_config -> 'confirmations', '{}'::jsonb), 'ALL')
                      OR jsonb_exists(coalesce(i.vehicle_inspection_config -> 'confirmations', '{}'::jsonb), ?)
                  )
                """, Integer.class,
                operationPlanId, checkpointId, operationVehicleId, operationVehicleId.toString());
        return count == null ? 0 : count;
    }

    public int countVehicleOnPlan(UUID operationVehicleId, UUID operationPlanId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_vehicles
                WHERE id = ? AND operation_plan_id = ?
                """, Integer.class, operationVehicleId, operationPlanId);
        return count == null ? 0 : count;
    }

    public boolean hasActiveFieldGrant(UUID accountId, UUID tourId) {
        return !jdbcTemplate.query("""
                SELECT 1 FROM trip_field_grants
                WHERE account_id = ?
                  AND operation_plan_id = ?
                  AND status = 'ACTIVE'
                  AND expires_at > now()
                LIMIT 1
                """,
                (rs, rowNum) -> 1,
                accountId, tourId).isEmpty();
    }

    public UUID findOpenSession(
            UUID tourId, UUID checkpointId, UUID operationVehicleId, UUID planItemId) {
        List<UUID> rows = jdbcTemplate.query("""
                SELECT id FROM attendance_sessions
                WHERE tour_id = ?
                  AND operation_checkpoint_id = ?
                  AND operation_vehicle_id = ?
                  AND operation_plan_item_id = ?
                  AND status = 'OPEN'
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                tourId, checkpointId, operationVehicleId, planItemId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * Most recent CLOSED session for the same tour/checkpoint/vehicle/plan-item scope.
     * Used by {@code startSession} to reopen and continue editing marks instead of minting
     * an empty PENDING roster when the guide returns to the same attendance stop.
     */
    public UUID findLatestClosedSession(
            UUID tourId, UUID checkpointId, UUID operationVehicleId, UUID planItemId) {
        List<UUID> rows = jdbcTemplate.query("""
                SELECT id FROM attendance_sessions
                WHERE tour_id = ?
                  AND operation_checkpoint_id = ?
                  AND operation_vehicle_id = ?
                  AND operation_plan_item_id = ?
                  AND status = 'CLOSED'
                ORDER BY COALESCE(closed_at, started_at, created_at) DESC, created_at DESC
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                tourId, checkpointId, operationVehicleId, planItemId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public void reopenSessionRow(UUID sessionId) {
        jdbcTemplate.update("""
                UPDATE attendance_sessions
                SET status = 'OPEN',
                    closed_by = NULL,
                    closed_at = NULL,
                    summary = NULL,
                    updated_at = now()
                WHERE id = ?
                  AND status = 'CLOSED'
                """,
                sessionId);
    }

    public int countSessionRecords(UUID sessionId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance_records WHERE session_id = ?",
                Integer.class,
                sessionId);
        return count == null ? 0 : count;
    }

    public List<StudentRosterItem> loadRosterByVehicle(UUID tourId, UUID operationVehicleId) {
        return jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id, brs.school_id
                FROM operation_vehicle_rosters ovr
                JOIN booking_roster_students brs ON brs.id = ovr.roster_student_id
                WHERE ovr.operation_vehicle_id = ?
                  AND ovr.active = true
                  AND brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                  AND brs.anonymized_at IS NULL
                ORDER BY brs.row_number ASC NULLS LAST
                """,
                (rs, rowNum) -> new StudentRosterItem(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("school_id", UUID.class)),
                operationVehicleId,
                tourId);
    }

    public List<StudentRosterItem> loadRoster(UUID tourId, List<UUID> groupIds) {
        if (groupIds != null && !groupIds.isEmpty()) {
            String groupColumn = rosterGroupColumn();
            if (groupColumn == null) {
                return List.of();
            }
            String placeholders = String.join(",", groupIds.stream().map(id -> "?").toList());
            List<Object> params = new ArrayList<>();
            params.add(tourId);
            params.addAll(groupIds);
            return jdbcTemplate.query("""
                    SELECT DISTINCT
                        brs.id AS roster_student_id,
                        brs.school_id
                    FROM booking_roster_students brs
                    WHERE brs.operation_plan_id = ?
                      AND brs.%s IN (%s)
                      AND brs.roster_status = 'ACTIVE'
                    ORDER BY roster_student_id
                    """.formatted(groupColumn, placeholders),
                    (rs, rowNum) -> new StudentRosterItem(
                            rs.getObject("roster_student_id", UUID.class),
                            rs.getObject("school_id", UUID.class)),
                    params.toArray());
        }

        return jdbcTemplate.query("""
                SELECT DISTINCT
                    brs.id AS roster_student_id,
                    brs.school_id
                FROM booking_roster_students brs
                WHERE brs.operation_plan_id = ?
                  AND brs.roster_status = 'ACTIVE'
                ORDER BY roster_student_id
                """,
                (rs, rowNum) -> new StudentRosterItem(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("school_id", UUID.class)),
                tourId);
    }

    public void insertAttendanceSession(
            UUID sessionId,
            UUID tourId,
            UUID schoolId,
            UUID checkpointId,
            UUID operationVehicleId,
            UUID planItemId,
            String sessionType,
            UUID startedBy) {
        if (hasAttendanceSessionVehicleColumn()) {
            jdbcTemplate.update("""
                    INSERT INTO attendance_sessions
                        (id, tour_id, school_id, operation_checkpoint_id, operation_vehicle_id, operation_plan_item_id,
                         session_type, status, started_by, started_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, now(), now(), now())
                    """,
                    sessionId,
                    tourId,
                    schoolId,
                    checkpointId,
                    operationVehicleId,
                    planItemId,
                    sessionType,
                    startedBy);
        } else {
            jdbcTemplate.update("""
                    INSERT INTO attendance_sessions
                        (id, tour_id, school_id, operation_checkpoint_id, operation_plan_item_id, session_type, status, started_by, started_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?, now(), now(), now())
                    """,
                    sessionId,
                    tourId,
                    schoolId,
                    checkpointId,
                    planItemId,
                    sessionType,
                    startedBy);
        }
    }

    /**
     * Latest known status per roster student across every session already opened for this tour
     * (any checkpoint, any vehicle), for students whose latest record is ABSENT — used to
     * carry-forward an absence (and its reason) straight into a newly opened session instead of
     * making the guide re-enter the same reason at every checkpoint. Correctly excludes a student
     * whose latest record is PRESENT even if they were absent earlier (e.g. joined late) — only
     * the single most recent record per student decides, via {@code DISTINCT ON}.
     */
    public Map<UUID, String> findLatestAbsentReasons(UUID tourId, List<UUID> rosterStudentIds) {
        if (rosterStudentIds == null || rosterStudentIds.isEmpty()) {
            return Map.of();
        }
        String studentColumn = attendanceRecordStudentColumn();
        String placeholders = String.join(",", rosterStudentIds.stream().map(id -> "?").toList());
        List<Object> params = new ArrayList<>();
        params.add(tourId);
        params.addAll(rosterStudentIds);

        List<Object[]> rows = jdbcTemplate.query("""
                SELECT DISTINCT ON (r.%1$s)
                    r.%1$s AS roster_student_id,
                    r.final_status,
                    r.override_reason
                FROM attendance_records r
                JOIN attendance_sessions s ON s.id = r.session_id
                WHERE s.tour_id = ?
                  AND r.%1$s IN (%2$s)
                  AND r.final_status IS NOT NULL
                  AND r.final_status <> 'PENDING'
                ORDER BY r.%1$s, COALESCE(r.recorded_at, r.updated_at) DESC, r.updated_at DESC
                """.formatted(studentColumn, placeholders),
                (rs, rowNum) -> new Object[] {
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("final_status"),
                        rs.getString("override_reason"),
                },
                params.toArray());

        Map<UUID, String> reasons = new LinkedHashMap<>();
        for (Object[] row : rows) {
            if (!"ABSENT".equals(row[1])) {
                continue;
            }
            reasons.put((UUID) row[0], (String) row[2]);
        }
        return reasons;
    }

    /**
     * @param carriedAbsentReasons rosterStudentId -> override reason (possibly null/blank) for
     *                             students whose most recent status elsewhere in this tour was
     *                             ABSENT — see {@link #findLatestAbsentReasons}. Those students get
     *                             a resolved ABSENT row instead of PENDING, so they need no action
     *                             from the guide but stay correctable via the normal manual-override
     *                             flow. Method is MANUAL_OVERRIDE (not a new CARRIED_FORWARD value)
     *                             — ck_attendance_records_method is a fixed DB check constraint with
     *                             no migration tooling in this repo (raw SQL, ddl-auto: none), so a
     *                             new method value would need a manually-run ALTER before this could
     *                               ship; MANUAL_OVERRIDE is already allowed and semantically close
     *                             enough (an override applied on the student's behalf). Pass
     *                             {@code Map.of()} to disable.
     */
    public void insertPendingAttendanceRecords(
            UUID sessionId,
            UUID checkpointId,
            List<UUID> rosterStudentIds,
            Map<UUID, String> carriedAbsentReasons) {
        String studentColumn = attendanceRecordStudentColumn();
        boolean hasCheckpointColumn = hasAttendanceRecordCheckpointColumn();
        String conflictTarget = attendanceRecordConflictTarget(studentColumn);

        String pendingColumns = hasCheckpointColumn
                ? "id, session_id, checkpoint_id, %s, final_status, method, created_at, updated_at".formatted(studentColumn)
                : "id, session_id, %s, final_status, method, created_at, updated_at".formatted(studentColumn);
        String pendingValues = hasCheckpointColumn
                ? "?, ?, ?, ?, 'PENDING', 'MANUAL_REQUIRED', now(), now()"
                : "?, ?, ?, 'PENDING', 'MANUAL_REQUIRED', now(), now()";
        String pendingInsertSql = """
                INSERT INTO attendance_records
                    (%s)
                VALUES (%s)
                ON CONFLICT %s DO NOTHING
                """.formatted(pendingColumns, pendingValues, conflictTarget);

        String carriedColumns = hasCheckpointColumn
                ? "id, session_id, checkpoint_id, %s, final_status, method, override_reason, recorded_at, created_at, updated_at".formatted(studentColumn)
                : "id, session_id, %s, final_status, method, override_reason, recorded_at, created_at, updated_at".formatted(studentColumn);
        String carriedValues = hasCheckpointColumn
                ? "?, ?, ?, ?, 'ABSENT', 'MANUAL_OVERRIDE', ?, now(), now(), now()"
                : "?, ?, ?, 'ABSENT', 'MANUAL_OVERRIDE', ?, now(), now(), now()";
        String carriedInsertSql = """
                INSERT INTO attendance_records
                    (%s)
                VALUES (%s)
                ON CONFLICT %s DO NOTHING
                """.formatted(carriedColumns, carriedValues, conflictTarget);

        // Batched (jdbcTemplate.batchUpdate), not a per-student jdbcTemplate.update(...) loop: the
        // DB here is remote (Supabase, not localhost — see application.yml/.env), so one round trip
        // per roster student (up to ~120 on a full-tour roster) turns startSession() into as many
        // sequential network round trips, easily adding up past mobile's 15s Dio timeout — this hit
        // hardest exactly when offline sync calls startSession() once per stale local session
        // queued up over a long test day. Splitting into (at most) two batches collapses that to
        // one or two round trips regardless of roster size.
        List<Object[]> carriedBatchArgs = new ArrayList<>();
        List<Object[]> pendingBatchArgs = new ArrayList<>();
        for (UUID rosterStudentId : rosterStudentIds) {
            // containsKey, not a null-check on the value — a carried absence can legitimately have
            // no reason recorded, and that must still take the "carried" branch, not "pending".
            boolean carried = carriedAbsentReasons != null && carriedAbsentReasons.containsKey(rosterStudentId);
            if (carried) {
                String carriedReason = carriedAbsentReasons.get(rosterStudentId);
                Object reasonParam = (carriedReason == null || carriedReason.isBlank()) ? null : carriedReason;
                carriedBatchArgs.add(hasCheckpointColumn
                        ? new Object[] {UUID.randomUUID(), sessionId, checkpointId, rosterStudentId, reasonParam}
                        : new Object[] {UUID.randomUUID(), sessionId, rosterStudentId, reasonParam});
                continue;
            }
            pendingBatchArgs.add(hasCheckpointColumn
                    ? new Object[] {UUID.randomUUID(), sessionId, checkpointId, rosterStudentId}
                    : new Object[] {UUID.randomUUID(), sessionId, rosterStudentId});
        }
        if (!carriedBatchArgs.isEmpty()) {
            jdbcTemplate.batchUpdate(carriedInsertSql, carriedBatchArgs);
        }
        if (!pendingBatchArgs.isEmpty()) {
            jdbcTemplate.batchUpdate(pendingInsertSql, pendingBatchArgs);
        }
    }

    public void updateSessionName(UUID sessionId, String name) {
        jdbcTemplate.update("""
                UPDATE attendance_sessions
                SET session_name = ?, updated_at = now()
                WHERE id = ?
                """,
                name,
                sessionId);
    }

    public LocalDate findDatabaseCurrentDate() {
        return jdbcTemplate.queryForObject("SELECT current_date", LocalDate.class);
    }

    // ---------------------------------------------------------------------
    // Override / close / results.
    // ---------------------------------------------------------------------

    public void upsertAttendanceRecordOverride(
            UUID sessionId,
            UUID checkpointId,
            UUID rosterStudentId,
            String finalStatus,
            String reason,
            UUID actorId) {
        String studentColumn = attendanceRecordStudentColumn();
        boolean hasCheckpointColumn = hasAttendanceRecordCheckpointColumn();
        String conflictTarget = attendanceRecordConflictTarget(studentColumn);

        if (hasCheckpointColumn) {
            jdbcTemplate.update("""
                INSERT INTO attendance_records
                    (id, session_id, checkpoint_id, %s, final_status, method, override_reason, overridden_by, overridden_at, recorded_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'MANUAL_OVERRIDE', ?, ?, now(), now(), now(), now())
                ON CONFLICT %s DO UPDATE SET
                    final_status = EXCLUDED.final_status,
                    method = 'MANUAL_OVERRIDE',
                    checkpoint_id = EXCLUDED.checkpoint_id,
                    override_reason = EXCLUDED.override_reason,
                    overridden_by = EXCLUDED.overridden_by,
                    overridden_at = now(),
                    recorded_at = now(),
                    updated_at = now()
                """.formatted(studentColumn, conflictTarget),
                    UUID.randomUUID(),
                    sessionId,
                    checkpointId,
                    rosterStudentId,
                    finalStatus,
                    reason,
                    actorId);
        } else {
            jdbcTemplate.update("""
                INSERT INTO attendance_records
                    (id, session_id, %s, final_status, method, override_reason, overridden_by, overridden_at, recorded_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'MANUAL_OVERRIDE', ?, ?, now(), now(), now(), now())
                ON CONFLICT %s DO UPDATE SET
                    final_status = EXCLUDED.final_status,
                    method = 'MANUAL_OVERRIDE',
                    override_reason = EXCLUDED.override_reason,
                    overridden_by = EXCLUDED.overridden_by,
                    overridden_at = now(),
                    recorded_at = now(),
                    updated_at = now()
                """.formatted(studentColumn, conflictTarget),
                    UUID.randomUUID(),
                    sessionId,
                    rosterStudentId,
                    finalStatus,
                    reason,
                    actorId);
        }
    }

    /** One already-validated record to write in {@link #batchUpsertAttendanceRecordOverride}. */
    public record OverrideBatchRow(
            UUID sessionId,
            UUID checkpointId,
            UUID rosterStudentId,
            String finalStatus,
            String reason,
            UUID actorId) {
    }

    /**
     * Batched form of {@link #upsertAttendanceRecordOverride} — same SQL, one round trip for the
     * whole list instead of one per row. Used by offline sync (`syncOffline()`), which can carry
     * dozens of records queued up over a long offline stretch; against the remote Supabase DB each
     * individual round trip is real network latency (~50ms), and syncOfflineAttendanceRecord()
     * already made several per record even before this write step. Safe to batch here specifically
     * because every row passed in has ALREADY been through the same conflict/session-status checks
     * syncOfflineAttendanceRecord() always did (session-match, not-CLOSED, no stale-version clash)
     * — this call only ever receives rows already decided to be writable, so a constraint violation
     * on one row (which would abort the whole JDBC batch) is not an expected/handled outcome here,
     * same as it already wasn't for the single-row form.
     */
    public void batchUpsertAttendanceRecordOverride(List<OverrideBatchRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        String studentColumn = attendanceRecordStudentColumn();
        boolean hasCheckpointColumn = hasAttendanceRecordCheckpointColumn();
        String conflictTarget = attendanceRecordConflictTarget(studentColumn);

        String sql = hasCheckpointColumn
                ? """
                INSERT INTO attendance_records
                    (id, session_id, checkpoint_id, %s, final_status, method, override_reason, overridden_by, overridden_at, recorded_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'MANUAL_OVERRIDE', ?, ?, now(), now(), now(), now())
                ON CONFLICT %s DO UPDATE SET
                    final_status = EXCLUDED.final_status,
                    method = 'MANUAL_OVERRIDE',
                    checkpoint_id = EXCLUDED.checkpoint_id,
                    override_reason = EXCLUDED.override_reason,
                    overridden_by = EXCLUDED.overridden_by,
                    overridden_at = now(),
                    recorded_at = now(),
                    updated_at = now()
                """.formatted(studentColumn, conflictTarget)
                : """
                INSERT INTO attendance_records
                    (id, session_id, %s, final_status, method, override_reason, overridden_by, overridden_at, recorded_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'MANUAL_OVERRIDE', ?, ?, now(), now(), now(), now())
                ON CONFLICT %s DO UPDATE SET
                    final_status = EXCLUDED.final_status,
                    method = 'MANUAL_OVERRIDE',
                    override_reason = EXCLUDED.override_reason,
                    overridden_by = EXCLUDED.overridden_by,
                    overridden_at = now(),
                    recorded_at = now(),
                    updated_at = now()
                """.formatted(studentColumn, conflictTarget);

        List<Object[]> batchArgs = rows.stream()
                .map(row -> hasCheckpointColumn
                        ? new Object[] {
                            UUID.randomUUID(), row.sessionId(), row.checkpointId(), row.rosterStudentId(),
                            row.finalStatus(), row.reason(), row.actorId()}
                        : new Object[] {
                            UUID.randomUUID(), row.sessionId(), row.rosterStudentId(),
                            row.finalStatus(), row.reason(), row.actorId()})
                .toList();
        jdbcTemplate.batchUpdate(sql, batchArgs);
    }

    public void closeSessionRow(UUID sessionId, UUID actorId, Timestamp closedAt, String summaryJson) {
        jdbcTemplate.update("""
                UPDATE attendance_sessions
                SET status = 'CLOSED', closed_by = ?, closed_at = ?, summary = ?::jsonb, updated_at = now()
                WHERE id = ?
                """,
                actorId,
                closedAt,
                summaryJson,
                sessionId);
    }

    public List<SessionResultRow> findSessionResults(UUID sessionId) {
        String studentColumn = attendanceRecordStudentColumn();
        String checkpointSelect = hasAttendanceRecordCheckpointColumn()
                ? "r.checkpoint_id"
                : "s.operation_checkpoint_id";
        return jdbcTemplate.query("""
                SELECT
                    r.%1$s AS roster_student_id,
                    %2$s AS checkpoint_id,
                    brs.full_name_encrypted,
                    brs.full_name_masked,
                    brs.row_number,
                    r.final_status,
                    r.method,
                    r.confidence,
                    r.override_reason
                FROM attendance_records r
                JOIN attendance_sessions s
                    ON s.id = r.session_id
                LEFT JOIN booking_roster_students brs
                    ON brs.id = r.%1$s
                WHERE r.session_id = ?
                ORDER BY checkpoint_id ASC, brs.row_number ASC
                """.formatted(studentColumn, checkpointSelect),
                (rs, rowNum) -> new SessionResultRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getObject("checkpoint_id", UUID.class),
                        rs.getString("full_name_encrypted"),
                        rs.getString("full_name_masked"),
                        (Integer) rs.getObject("row_number"),
                        rs.getString("final_status"),
                        rs.getString("method"),
                        rs.getBigDecimal("confidence"),
                        rs.getString("override_reason")),
                sessionId);
    }

    // ---------------------------------------------------------------------
    // Offline sync helpers.
    // ---------------------------------------------------------------------

    public int countSessionMatchingPlanItem(UUID sessionId, UUID planItemId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM attendance_sessions
                WHERE id = ? AND operation_plan_item_id = ?
                """, Integer.class, sessionId, planItemId);
        return count == null ? 0 : count;
    }

    /**
     * @param defaultCheckpointId used only when the deployed schema has no {@code checkpoint_id}
     *                            column on {@code attendance_records} (falls back to the session's
     *                            operation_checkpoint_id).
     */
    public AttendanceRecordSnapshot findCurrentAttendanceRecord(
            UUID sessionId, UUID rosterStudentId, UUID defaultCheckpointId) {
        String studentColumn = attendanceRecordStudentColumn();
        try {
            if (hasAttendanceRecordCheckpointColumn()) {
                return jdbcTemplate.queryForObject("""
                        SELECT session_id, checkpoint_id, %1$s AS roster_student_id, final_status, method, override_reason, updated_at
                        FROM attendance_records
                        WHERE session_id = ? AND checkpoint_id = ? AND %1$s = ?
                        """.formatted(studentColumn),
                        (rs, rowNum) -> new AttendanceRecordSnapshot(
                                rs.getObject("session_id", UUID.class),
                                rs.getObject("checkpoint_id", UUID.class),
                                rs.getObject("roster_student_id", UUID.class),
                                rs.getString("final_status"),
                                rs.getString("method"),
                                rs.getString("override_reason"),
                                rs.getTimestamp("updated_at") == null ? null : rs.getTimestamp("updated_at").toInstant()),
                        sessionId,
                        defaultCheckpointId,
                        rosterStudentId);
            }
            return jdbcTemplate.queryForObject("""
                    SELECT session_id, %1$s AS roster_student_id, final_status, method, override_reason, updated_at
                    FROM attendance_records
                    WHERE session_id = ? AND %1$s = ?
                    """.formatted(studentColumn),
                    (rs, rowNum) -> new AttendanceRecordSnapshot(
                            rs.getObject("session_id", UUID.class),
                            defaultCheckpointId,
                            rs.getObject("roster_student_id", UUID.class),
                            rs.getString("final_status"),
                            rs.getString("method"),
                            rs.getString("override_reason"),
                            rs.getTimestamp("updated_at") == null ? null : rs.getTimestamp("updated_at").toInstant()),
                    sessionId,
                    rosterStudentId);
        } catch (EmptyResultDataAccessException exception) {
            return null;
        }
    }

    // ---------------------------------------------------------------------
    // Actor scope / access.
    // ---------------------------------------------------------------------

    public List<UUID> findActorVehicleIds(UUID actorId, UUID tourId) {
        return jdbcTemplate.query("""
                SELECT ov.id
                FROM operation_vehicles ov
                WHERE ov.operation_plan_id = ?
                  AND (
                      EXISTS (
                          SELECT 1
                          FROM user_profiles guide
                          WHERE guide.id = ov.tour_guide_profile_id
                            AND guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying bra
                          LEFT JOIN user_profiles guide
                            ON guide.id = bra.user_profile_id
                          WHERE bra.operation_plan_id = ov.operation_plan_id
                            AND bra.operation_vehicle_id = ov.id
                            AND bra.participant_role = 'TOUR_GUIDE'
                            AND bra.roster_status = 'ACTIVE'
                            AND (
                                bra.account_id = ?
                                OR (
                                    guide.account_id = ?
                                    AND guide.role_type = 'TOUR_GUIDE'
                                    AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                                )
                            )
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM booking_roster_accompanying accompanying
                          WHERE accompanying.operation_plan_id = ov.operation_plan_id
                            AND accompanying.operation_vehicle_id = ov.id
                            AND accompanying.account_id = ?
                            AND accompanying.participant_role IN (
                                'TEACHER', 'HOMEROOM_TEACHER', 'ACCOMPANYING_PARENT')
                            AND accompanying.roster_status = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1
                          FROM trip_field_grants tfg
                          WHERE tfg.operation_plan_id = ov.operation_plan_id
                            AND tfg.operation_vehicle_id = ov.id
                            AND tfg.account_id = ?
                            AND tfg.status = 'ACTIVE'
                            AND tfg.participant_role IN (
                                'TEACHER', 'HOMEROOM_TEACHER', 'ACCOMPANYING_PARENT')
                            AND (tfg.expires_at IS NULL OR tfg.expires_at > now())
                      )
                  )
                ORDER BY ov.created_at ASC
                """,
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                tourId,
                actorId,
                actorId,
                actorId,
                actorId,
                actorId);
    }

    public boolean isAccompanyingTeacher(UUID actorId, UUID tourId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM booking_roster_accompanying
                WHERE operation_plan_id = ?
                  AND account_id = ?
                  AND participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                  AND roster_status = 'ACTIVE'
                """,
                Integer.class,
                tourId,
                actorId);
        return count != null && count > 0;
    }

    public int countSchoolRepAccessibleActiveTour(UUID tourId, int leadDays) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                WHERE op.id = ?
                  AND op.status <> 'CANCELLED'
                  AND (
                      b.status = 'ONGOING'
                      OR op.status = 'IN_PROGRESS'
                      OR (
                          b.status = 'CONFIRMED'
                          AND b.desired_tour_date >= current_date
                          AND b.desired_tour_date <= current_date + ?
                          AND op.status <> 'COMPLETED'
                      )
                      OR (
                          op.status = 'COMPLETED'
                          AND op.updated_at >= now() - interval '30 days'
                      )
                  )
                """,
                Integer.class,
                tourId,
                leadDays);
        return count == null ? 0 : count;
    }

    /**
     * @return true when the actor is assigned to (or leading) an active/prep/recent-completed tour;
     *         throws {@link EmptyResultDataAccessException} up to the caller for legacy behavior.
     */
    public boolean existsActiveTourForActor(UUID actorId, UUID tourId, int leadDays) {
        Boolean active = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM operation_plans op
                    JOIN bookings b ON b.id = op.booking_id
                    WHERE op.id = ?
                      AND op.status <> 'CANCELLED'
                      AND (
                          b.status = 'ONGOING'
                          OR op.status = 'IN_PROGRESS'
                          OR (
                              b.status = 'CONFIRMED'
                              AND b.desired_tour_date >= current_date
                              AND b.desired_tour_date <= current_date + ?
                              AND op.status <> 'COMPLETED'
                          )
                          OR (
                              op.status = 'COMPLETED'
                              AND op.updated_at >= now() - interval '30 days'
                          )
                      )
                      AND (
                          EXISTS (
                              SELECT 1
                              FROM user_profiles guide
                              JOIN operation_vehicles ov
                                ON ov.tour_guide_profile_id = guide.id
                               AND ov.operation_plan_id = op.id
                              WHERE guide.account_id = ?
                                AND guide.role_type = 'TOUR_GUIDE'
                                AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                          )
                          OR EXISTS (
                              SELECT 1
                              FROM booking_roster_accompanying bra
                              JOIN user_profiles guide
                                ON guide.id = bra.user_profile_id
                              WHERE bra.operation_plan_id = op.id
                                AND bra.participant_role = 'TOUR_GUIDE'
                                AND bra.roster_status = 'ACTIVE'
                                AND bra.operation_vehicle_id IS NOT NULL
                                AND guide.account_id = ?
                                AND guide.role_type = 'TOUR_GUIDE'
                                AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                          )
                          OR EXISTS (
                              SELECT 1
                              FROM jsonb_array_elements(COALESCE(op.staff, '[]'::jsonb)) staff_entry
                              WHERE (NULLIF(staff_entry->>'accountId', ''))::uuid = ?
                                AND COALESCE((staff_entry->>'active')::boolean, true)
                          )
                          OR EXISTS (
                              SELECT 1
                              FROM booking_roster_accompanying accompanying
                              WHERE accompanying.operation_plan_id = op.id
                                AND accompanying.account_id = ?
                                AND accompanying.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                                AND accompanying.roster_status = 'ACTIVE'
                          )
                      )
                )
                """,
                Boolean.class,
                tourId,
                leadDays,
                actorId,
                actorId,
                actorId,
                actorId);
        return Boolean.TRUE.equals(active);
    }

    // ---------------------------------------------------------------------
    // Session status / record lookup helpers.
    // ---------------------------------------------------------------------

    /**
     * @throws EmptyResultDataAccessException when the session is missing — the service maps this
     *         to a 404 domain error so callers see the same behavior as before the migration.
     */
    public String findSessionStatus(UUID sessionId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM attendance_sessions WHERE id = ?",
                String.class,
                sessionId);
    }

    public int countRosterStudentInSession(UUID sessionId, UUID rosterStudentId) {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT count(*)
                FROM attendance_sessions session_row
                JOIN booking_roster_students brs
                  ON brs.operation_plan_id = session_row.tour_id
                WHERE session_row.id = ?
                  AND brs.id = ?
                  AND brs.roster_status = 'ACTIVE'
                """,
                Integer.class,
                sessionId,
                rosterStudentId);
        return count == null ? 0 : count;
    }

    /**
     * Batched form of {@link #countRosterStudentInSession} — one round trip to check membership
     * for every roster student sharing this session in an offline-sync batch, instead of one
     * round trip per student. Returns the subset of {@code rosterStudentIds} that IS in the
     * session (same ACTIVE-roster rule as the single-student form).
     */
    public Set<UUID> filterRosterStudentsInSession(UUID sessionId, Collection<UUID> rosterStudentIds) {
        if (rosterStudentIds == null || rosterStudentIds.isEmpty()) {
            return Set.of();
        }
        List<UUID> ids = new ArrayList<>(rosterStudentIds);
        String placeholders = String.join(",", ids.stream().map(id -> "?").toList());
        List<Object> params = new ArrayList<>();
        params.add(sessionId);
        params.addAll(ids);
        return new HashSet<>(jdbcTemplate.query("""
                SELECT brs.id
                FROM attendance_sessions session_row
                JOIN booking_roster_students brs
                  ON brs.operation_plan_id = session_row.tour_id
                WHERE session_row.id = ?
                  AND brs.id IN (%s)
                  AND brs.roster_status = 'ACTIVE'
                """.formatted(placeholders),
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                params.toArray()));
    }

    /**
     * @throws EmptyResultDataAccessException when the session is missing.
     * @return {@code operation_checkpoint_id} for the session, or {@code null} when the column is null.
     */
    public UUID findSessionOperationCheckpointId(UUID sessionId) {
        return jdbcTemplate.queryForObject(
                "SELECT operation_checkpoint_id FROM attendance_sessions WHERE id = ?",
                UUID.class,
                sessionId);
    }

    public AttendanceRecordResponse findAttendanceRecord(
            UUID sessionId, UUID checkpointId, UUID rosterStudentId, UUID fallbackCheckpointId) {
        String studentColumn = attendanceRecordStudentColumn();
        if (hasAttendanceRecordCheckpointColumn()) {
            return jdbcTemplate.queryForObject("""
                SELECT session_id, checkpoint_id, %1$s AS roster_student_id, final_status, method, confidence, override_reason, recorded_at
                FROM attendance_records
                WHERE session_id = ? AND checkpoint_id = ? AND %1$s = ?
                """.formatted(studentColumn),
                    (rs, rowNum) -> new AttendanceRecordResponse(
                            rs.getObject("session_id", UUID.class),
                            rs.getObject("checkpoint_id", UUID.class),
                            rs.getObject("roster_student_id", UUID.class),
                            rs.getString("final_status"),
                            rs.getString("method"),
                            rs.getBigDecimal("confidence"),
                            rs.getString("override_reason"),
                            rs.getTimestamp("recorded_at") == null ? null : rs.getTimestamp("recorded_at").toInstant()),
                    sessionId,
                    checkpointId,
                    rosterStudentId);
        }

        return jdbcTemplate.queryForObject("""
                SELECT session_id, %1$s AS roster_student_id, final_status, method, confidence, override_reason, recorded_at
                FROM attendance_records
                WHERE session_id = ? AND %1$s = ?
                """.formatted(studentColumn),
                (rs, rowNum) -> new AttendanceRecordResponse(
                        rs.getObject("session_id", UUID.class),
                        fallbackCheckpointId,
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("final_status"),
                        rs.getString("method"),
                        rs.getBigDecimal("confidence"),
                        rs.getString("override_reason"),
                        rs.getTimestamp("recorded_at") == null ? null : rs.getTimestamp("recorded_at").toInstant()),
                sessionId,
                rosterStudentId);
    }

    public List<Map<String, Object>> queryStatusCounts(UUID sessionId) {
        return jdbcTemplate.queryForList("""
                SELECT final_status, count(*) AS count, count(overridden_by) AS overridden
                FROM attendance_records
                WHERE session_id = ?
                GROUP BY final_status
                """,
                sessionId);
    }

    public int countActiveOperationPlan(UUID tourId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM operation_plans WHERE id = ? AND status <> 'CANCELLED'",
                Integer.class,
                tourId);
        return count == null ? 0 : count;
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    // ---------------------------------------------------------------------
    // Row records exposed to the service. Public so the service can consume them
    // without leaking JdbcTemplate wiring.
    // ---------------------------------------------------------------------

    public record ActiveTourStudentRow(
            UUID rosterStudentId,
            String studentCode,
            String fullNameEncrypted,
            String fullNameMasked,
            Integer rowNumber,
            LocalDate dateOfBirth,
            String gender,
            UUID classId,
            String className,
            UUID operationVehicleId,
            String vehicleLabel) {
    }

    public record ItineraryCheckpointRow(
            UUID id,
            int sortOrder,
            String kind,
            UUID activityId,
            String name,
            Instant plannedStart,
            String activityName,
            String destinationName,
            UUID destinationId) {
    }

    public record ItineraryItemRow(
            UUID planItemId,
            String itemKind,
            UUID checkpointId,
            String checkpointName,
            String checkpointKind,
            UUID operationVehicleId,
            String vehicleLabel,
            String title,
            boolean required,
            Instant plannedStart,
            Instant plannedEnd,
            int sortOrder,
            UUID activityId,
            String activityName,
            String destinationName,
            String legType) {
    }

    public record ActiveSessionRow(
            UUID sessionId,
            UUID checkpointId,
            UUID planItemId,
            UUID operationVehicleId,
            String sessionName,
            String sessionType,
            String status,
            Instant startedAt,
            Instant closedAt) {
    }

    public record HistoryActivityRow(
            UUID planItemId,
            UUID checkpointId,
            String title,
            String activityName,
            String destinationName,
            String checkpointName,
            String checkpointKind,
            String itemKind,
            String legType,
            Instant plannedStart,
            Instant plannedEnd,
            UUID operationVehicleId,
            String vehicleLabel) {
    }

    public record HistorySessionRow(
            UUID sessionId,
            UUID checkpointId,
            UUID planItemId,
            UUID operationVehicleId,
            String sessionName,
            String sessionType,
            String status,
            Instant startedAt,
            Instant closedAt,
            String startedByName) {
    }

    public record HistoryStudentRow(
            UUID rosterStudentId,
            String studentCode,
            String fullNameEncrypted,
            String fullNameMasked,
            Integer rowNumber,
            String className,
            String gender,
            UUID operationVehicleId,
            String vehicleLabel) {
    }

    public record HistoryRecordRow(
            UUID sessionId,
            UUID rosterStudentId,
            String status,
            String method,
            BigDecimal confidence,
            Instant recordedAt,
            Instant overriddenAt,
            String overrideReason,
            UUID markedByAccountId,
            String markedByName,
            String sessionName) {
    }

    public record SessionResultRow(
            UUID rosterStudentId,
            UUID checkpointId,
            String fullNameEncrypted,
            String fullNameMasked,
            Integer rowNumber,
            String finalStatus,
            String method,
            BigDecimal confidence,
            String overrideReason) {
    }

    public record StudentRosterItem(UUID rosterStudentId, UUID schoolId) {
    }

    public record PlannedAttendanceItem(
            UUID planItemId,
            UUID operationPlanId,
            UUID checkpointId,
            Instant plannedStart,
            Instant plannedEnd) {
    }

    public record AttendanceRecordSnapshot(
            UUID sessionId,
            UUID checkpointId,
            UUID rosterStudentId,
            String finalStatus,
            String method,
            String overrideReason,
            Instant updatedAt) {

        public Long serverVersion() {
            return updatedAt == null ? null : updatedAt.toEpochMilli();
        }
    }
}
