package com.ventourkids.features.identity.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class SchoolTourAccessJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public SchoolTourAccessJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UUID> findPlanSchoolIds(UUID operationPlanId) {
        return jdbcTemplate.query("""
                SELECT COALESCE(b.school_id, srp.school_id) AS school_id
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN user_profiles srp
                  ON srp.id = b.school_representative_profile_id
                 AND srp.role_type = 'SCHOOL_REP'
                WHERE op.id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getObject("school_id", UUID.class),
                operationPlanId);
    }

    public List<UUID> findBookingSchoolIds(UUID bookingId) {
        return jdbcTemplate.query("""
                SELECT COALESCE(b.school_id, srp.school_id) AS school_id
                FROM bookings b
                LEFT JOIN user_profiles srp
                  ON srp.id = b.school_representative_profile_id
                 AND srp.role_type = 'SCHOOL_REP'
                WHERE b.id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getObject("school_id", UUID.class),
                bookingId);
    }
}
