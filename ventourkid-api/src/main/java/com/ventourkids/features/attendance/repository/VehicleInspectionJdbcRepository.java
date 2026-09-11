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

    public record TeacherContactRow(String email, String phone) {
    }

    public record VehicleIdentityRow(String plateNumber, String driverName, String driverPhone) {
    }
}
