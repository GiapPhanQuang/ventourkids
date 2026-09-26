package com.ventourkids.management.admin.repository;

import com.ventourkids.management.admin.dto.CompletedPlanOptionResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class DevManualJobJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public DevManualJobJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<CompletedPlanOptionResponse> listCompletedPlans() {
        return jdbcTemplate.query("""
                SELECT op.id AS operation_plan_id,
                       b.id AS booking_id,
                       COALESCE(tp.name, 'Hoạt động trải nghiệm') AS tour_name,
                       COALESCE(sch.name, '') AS school_name,
                       op.planned_date,
                       op.updated_at AS completed_at
                FROM operation_plans op
                JOIN bookings b ON b.id = op.booking_id
                LEFT JOIN tour_packages tp ON tp.id = b.tour_package_id
                LEFT JOIN schools sch ON sch.id = b.school_id
                WHERE op.status = 'COMPLETED'
                  AND NOT EXISTS (
                      SELECT 1
                      FROM audit_logs al
                      WHERE al.target_id = op.id
                        AND al.target_type = 'OPERATION_PLAN'
                        AND (
                            al.action = 'FACE_ENROLLMENT_PURGED'
                            OR (
                                al.action = 'DEV_MANUAL_JOB_RUN'
                                AND al.reason IN (
                                    'FACE_RETENTION',
                                    'MEDIA_TELEMETRY_LIVESTREAM',
                                    'ROSTER_ANONYMIZE',
                                    'RUN_ALL'
                                )
                            )
                        )
                  )
                ORDER BY op.updated_at DESC NULLS LAST
                LIMIT 100
                """,
                (rs, rowNum) -> new CompletedPlanOptionResponse(
                        rs.getObject("operation_plan_id", UUID.class),
                        rs.getObject("booking_id", UUID.class),
                        rs.getString("tour_name"),
                        rs.getString("school_name"),
                        rs.getDate("planned_date") == null ? null : rs.getDate("planned_date").toLocalDate(),
                        rs.getTimestamp("completed_at") == null ? null : rs.getTimestamp("completed_at").toInstant()));
    }
}
