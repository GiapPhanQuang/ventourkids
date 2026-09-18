package com.ventourkids.features.parent.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class InvitationAuthorizationJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public InvitationAuthorizationJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UUID> findBookingSchoolIdsForPlan(UUID operationPlanId) {
        return jdbcTemplate.query("""
                SELECT b.school_id
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                WHERE op.id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getObject("school_id", UUID.class),
                operationPlanId);
    }
}
