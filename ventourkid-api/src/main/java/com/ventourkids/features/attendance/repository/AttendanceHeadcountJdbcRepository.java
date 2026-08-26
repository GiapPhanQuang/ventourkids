package com.ventourkids.features.attendance.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class AttendanceHeadcountJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public AttendanceHeadcountJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public int countActorOnTour(UUID tourId, UUID actorId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM operation_plans op
                WHERE op.id = ?
                  AND (
                      EXISTS (
                          SELECT 1 FROM booking_roster_accompanying bra
                          WHERE bra.operation_plan_id = op.id
                            AND bra.account_id = ?
                            AND bra.roster_status = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1 FROM account_roles ar
                          JOIN roles r ON r.id = ar.role_id
                          WHERE ar.account_id = ?
                            AND upper(r.code) IN ('TOUR_OPERATOR_STAFF', 'TOUR_MANAGER', 'ADMIN')
                      )
                  )
                """, Integer.class, tourId, actorId, actorId);
        return count == null ? 0 : count;
    }

    public int countOpsRole(UUID actorId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM account_roles ar
                JOIN roles r ON r.id = ar.role_id
                WHERE ar.account_id = ?
                  AND upper(r.code) IN ('TOUR_OPERATOR_STAFF', 'TOUR_MANAGER', 'ADMIN')
                """, Integer.class, actorId);
        return count == null ? 0 : count;
    }

    public int countGuideForVehicle(UUID tourId, UUID actorId, UUID vehicleId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM booking_roster_accompanying bra
                WHERE bra.operation_plan_id = ?
                  AND bra.account_id = ?
                  AND bra.participant_role = 'TOUR_GUIDE'
                  AND bra.roster_status = 'ACTIVE'
                  AND (bra.operation_vehicle_id = ? OR bra.operation_vehicle_id IS NULL)
                """, Integer.class, tourId, actorId, vehicleId);
        return count == null ? 0 : count;
    }

    public int countVehicleOnPlan(UUID vehicleId, UUID planId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM operation_vehicles
                WHERE id = ? AND operation_plan_id = ?
                """, Integer.class, vehicleId, planId);
        return count == null ? 0 : count;
    }

    public int countActiveStudentsOnVehicle(UUID vehicleId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)::int
                FROM operation_vehicle_rosters
                WHERE operation_vehicle_id = ? AND active = true
                """, Integer.class, vehicleId);
        return count == null ? 0 : count;
    }

    public int countActiveTeachersOnVehicle(UUID tourId, UUID vehicleId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)::int
                FROM booking_roster_accompanying
                WHERE operation_plan_id = ?
                  AND operation_vehicle_id = ?
                  AND roster_status = 'ACTIVE'
                  AND participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                """, Integer.class, tourId, vehicleId);
        return count == null ? 0 : count;
    }

    public int countActiveParentsOnVehicle(UUID tourId, UUID vehicleId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT count(*)::int
                FROM booking_roster_accompanying
                WHERE operation_plan_id = ?
                  AND operation_vehicle_id = ?
                  AND roster_status = 'ACTIVE'
                  AND participant_role = 'ACCOMPANYING_PARENT'
                """, Integer.class, tourId, vehicleId);
        return count == null ? 0 : count;
    }

    public List<String> findHeadcountConfigsByPlan(UUID operationPlanId) {
        return jdbcTemplate.query("""
                SELECT actual_headcount_config::text
                FROM operation_plan_items
                WHERE operation_plan_id = ?
                  AND item_kind = 'ACTUAL_HEADCOUNT'
                """,
                (rs, rowNum) -> rs.getString(1),
                operationPlanId);
    }

    public List<Map<String, Object>> findVehicleLabels(UUID operationPlanId) {
        return jdbcTemplate.queryForList("""
                SELECT id::text AS id,
                       COALESCE(NULLIF(btrim(external_label), ''), NULLIF(btrim(plate_number), ''), vehicle_type) AS label
                FROM operation_vehicles
                WHERE operation_plan_id = ?
                """, operationPlanId);
    }
}
