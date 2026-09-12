package com.ventourkids.features.attendance.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class VehicleInspectionJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public VehicleInspectionJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public int countTeacherRole(UUID actorId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM account_roles ar
                JOIN roles r ON r.id = ar.role_id
                WHERE ar.account_id = ?
                  AND upper(r.code) = 'TEACHER'
                """, Integer.class, actorId);
        return count == null ? 0 : count;
    }

    public List<TeacherContactRow> findTeacherContact(UUID actorId) {
        return jdbcTemplate.query("""
                SELECT email, phone_number
                FROM accounts
                WHERE id = ?
                """,
                (rs, n) -> new TeacherContactRow(rs.getString("email"), rs.getString("phone_number")),
                actorId);
    }

    public UUID findLeadOperatorStaffProfileId(UUID operationPlanId) {
        List<UUID> rows = jdbcTemplate.query("""
                SELECT lead_operator_staff_profile_id
                FROM operation_plans
                WHERE id = ?
                """,
                (rs, n) -> rs.getObject("lead_operator_staff_profile_id", UUID.class),
                operationPlanId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public VehicleIdentityRow findVehicleIdentity(UUID operationVehicleId) {
        if (operationVehicleId == null) {
            return null;
        }
        List<VehicleIdentityRow> rows = jdbcTemplate.query("""
                SELECT plate_number, driver_name, driver_phone
                FROM operation_vehicles
                WHERE id = ?
                """,
                (rs, n) -> new VehicleIdentityRow(
                        rs.getString("plate_number"),
                        rs.getString("driver_name"),
                        rs.getString("driver_phone")),
                operationVehicleId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public String findTourLabel(UUID operationPlanId) {
        List<String> rows = jdbcTemplate.query("""
                SELECT coalesce(nullif(trim(b.tour_name), ''), nullif(trim(s.name), ''), 'Tour')
                FROM operation_plans op
                LEFT JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN schools s ON s.id = b.school_id
                WHERE op.id = ?
                """,
                (rs, n) -> rs.getString(1),
                operationPlanId);
        return rows.isEmpty() || rows.get(0) == null ? "Tour" : rows.get(0);
    }

    public String findSchoolName(UUID operationPlanId) {
        List<String> rows = jdbcTemplate.query("""
                SELECT coalesce(nullif(trim(s.name), ''), 'Nhà trường')
                FROM operation_plans op
                LEFT JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN schools s ON s.id = b.school_id
                WHERE op.id = ?
                """,
                (rs, n) -> rs.getString(1),
                operationPlanId);
        return rows.isEmpty() || rows.get(0) == null ? "Nhà trường" : rows.get(0);
    }

    public UUID findBookingId(UUID operationPlanId) {
        List<UUID> rows = jdbcTemplate.query("""
                SELECT booking_id
                FROM operation_plans
                WHERE id = ?
                """,
                (rs, n) -> rs.getObject("booking_id", UUID.class),
                operationPlanId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * Open inspection failures ({@code awaitingReplacement=true}).
     * When {@code leadOperatorProfileId} is non-null, only that lead's plans are returned
     * (tour operator staff). Pass null for TM/Admin (all open failures).
     */
    public List<OpenFailureRow> findOpenFailures(UUID leadOperatorProfileId) {
        return jdbcTemplate.query("""
                SELECT
                    opi.operation_plan_id,
                    opi.id AS plan_item_id,
                    CASE
                        WHEN f.key ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                            THEN f.key::uuid
                        ELSE NULL
                    END AS operation_vehicle_id,
                    op.booking_id,
                    op.planned_date,
                    coalesce(
                        nullif(trim(tp.name), ''),
                        nullif(trim(s.name), ''),
                        'Tour') AS tour_label,
                    coalesce(nullif(trim(s.name), ''), 'Nhà trường') AS school_name,
                    coalesce(
                        nullif(trim(f.value->>'failedPlate'), ''),
                        ov.plate_number) AS failed_plate,
                    coalesce(
                        nullif(trim(f.value->>'failedDriverName'), ''),
                        ov.driver_name) AS failed_driver_name,
                    f.value->>'reason' AS reason,
                    f.value->>'failedAt' AS failed_at,
                    coalesce((f.value->>'awaitingReplacement')::boolean, false) AS awaiting_replacement,
                    f.value->'checks' AS checks_json
                FROM operation_plan_items opi
                JOIN operation_plans op ON op.id = opi.operation_plan_id
                LEFT JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN schools s ON s.id = b.school_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                CROSS JOIN LATERAL jsonb_each(
                    CASE
                        WHEN jsonb_typeof(opi.vehicle_inspection_config::jsonb -> 'failures') = 'object'
                            THEN opi.vehicle_inspection_config::jsonb -> 'failures'
                        ELSE '{}'::jsonb
                    END
                ) AS f(key, value)
                LEFT JOIN operation_vehicles ov ON ov.id = CASE
                    WHEN f.key ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                        THEN f.key::uuid
                    ELSE NULL
                END
                WHERE upper(opi.item_kind) = 'VEHICLE_INSPECTION'
                  AND coalesce((f.value->>'awaitingReplacement')::boolean, false) = true
                  AND (?::uuid IS NULL OR op.lead_operator_staff_profile_id = ?)
                ORDER BY f.value->>'failedAt' DESC NULLS LAST
                """,
                (rs, n) -> new OpenFailureRow(
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("plan_item_id", UUID.class),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getObject("planned_date", java.time.LocalDate.class),
                        rs.getString("tour_label"),
                        rs.getString("school_name"),
                        rs.getString("failed_plate"),
                        rs.getString("failed_driver_name"),
                        rs.getString("reason"),
                        rs.getString("failed_at"),
                        rs.getBoolean("awaiting_replacement"),
                        rs.getString("checks_json")),
                leadOperatorProfileId,
                leadOperatorProfileId);
    }

    public record TeacherContactRow(String email, String phone) {
    }

    public record VehicleIdentityRow(String plateNumber, String driverName, String driverPhone) {
    }

    public record OpenFailureRow(
            UUID operationPlanId,
            UUID planItemId,
            UUID operationVehicleId,
            UUID bookingId,
            java.time.LocalDate plannedDate,
            String tourLabel,
            String schoolName,
            String failedPlate,
            String failedDriverName,
            String reason,
            String failedAt,
            boolean awaitingReplacement,
            String checksJson
    ) {
    }
}
