package com.ventourkids.features.attendance.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Read model for the latest boarding/alighting state of each student in an operation plan.
 * Supports the legacy {@code student_id} column retained by the deployed backup and the
 * newer {@code roster_student_id} column used by current attendance code.
 */
@Repository
public class AttendanceBoardingStateRepository {

    private final JdbcTemplate jdbcTemplate;

    public AttendanceBoardingStateRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Returns only students whose latest BOARDING/ALIGHTING record is BOARDING + PRESENT,
     * mapped to the vehicle of that boarding session.
     */
    public Map<UUID, UUID> findBoardedStudentVehicleIds(UUID operationPlanId) {
        String studentColumn = hasColumn("roster_student_id") ? "roster_student_id" : "student_id";
        List<AttendanceState> latestStates = jdbcTemplate.query("""
                SELECT DISTINCT ON (r.%1$s)
                    r.%1$s AS roster_student_id,
                    r.final_status,
                    UPPER(COALESCE(i.attendance_config ->> 'legType', '')) AS leg_type,
                    s.operation_vehicle_id
                FROM attendance_records r
                JOIN attendance_sessions s ON s.id = r.session_id
                JOIN operation_plan_items i ON i.id = s.operation_plan_item_id
                WHERE s.tour_id = ?
                  AND UPPER(COALESCE(i.attendance_config ->> 'legType', '')) IN ('BOARDING', 'ALIGHTING')
                ORDER BY r.%1$s,
                    COALESCE(r.recorded_at, r.overridden_at, r.updated_at, r.created_at) DESC,
                    r.id DESC
                """.formatted(studentColumn),
                (rs, rowNum) -> new AttendanceState(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("final_status"),
                        rs.getString("leg_type"),
                        rs.getObject("operation_vehicle_id", UUID.class)),
                operationPlanId);

        Map<UUID, UUID> boarded = new HashMap<>();
        for (AttendanceState state : latestStates) {
            if ("BOARDING".equals(state.legType()) && "PRESENT".equalsIgnoreCase(state.finalStatus())
                    && state.operationVehicleId() != null) {
                boarded.put(state.rosterStudentId(), state.operationVehicleId());
            }
        }
        return boarded;
    }

    private boolean hasColumn(String columnName) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name = 'attendance_records'
                  AND column_name = ?
                """, Integer.class, columnName);
        return count != null && count > 0;
    }

    private record AttendanceState(UUID rosterStudentId, String finalStatus, String legType, UUID operationVehicleId) {}
}
