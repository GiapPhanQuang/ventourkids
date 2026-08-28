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

    public record TeacherContactRow(String email, String phone) {
    }
}
