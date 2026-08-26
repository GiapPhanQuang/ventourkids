package com.ventourkids.features.attendance.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
public class FieldAllergyAlertJdbcRepository {

    private final JdbcTemplate jdbcTemplate;

    public FieldAllergyAlertJdbcRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UUID> findAssignedVehicleIds(UUID operationPlanId, UUID actorId) {
        return jdbcTemplate.query("""
                SELECT ov.id
                FROM operation_vehicles ov
                WHERE ov.operation_plan_id = ?
                  AND (
                      EXISTS (
                          SELECT 1 FROM user_profiles guide
                          WHERE guide.id = ov.tour_guide_profile_id
                            AND guide.account_id = ?
                            AND guide.role_type = 'TOUR_GUIDE'
                            AND COALESCE(guide.status, 'ACTIVE') = 'ACTIVE'
                      )
                      OR EXISTS (
                          SELECT 1 FROM booking_roster_accompanying bra
                          LEFT JOIN user_profiles guide ON guide.id = bra.user_profile_id
                          WHERE bra.operation_plan_id = ov.operation_plan_id
                            AND bra.operation_vehicle_id = ov.id
                            AND bra.participant_role = 'TOUR_GUIDE'
                            AND bra.roster_status = 'ACTIVE'
                            AND (bra.account_id = ? OR (guide.account_id = ? AND guide.role_type = 'TOUR_GUIDE'))
                      )
                      OR EXISTS (
                          SELECT 1 FROM booking_roster_accompanying teacher
                          WHERE teacher.operation_plan_id = ov.operation_plan_id
                            AND teacher.operation_vehicle_id = ov.id
                            AND teacher.account_id = ?
                            AND teacher.participant_role IN ('TEACHER', 'HOMEROOM_TEACHER')
                            AND teacher.roster_status = 'ACTIVE'
                      )
                  )
                ORDER BY ov.created_at ASC
                """,
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                operationPlanId, actorId, actorId, actorId, actorId);
    }

    public List<VehicleStudentRow> findStudentsOnVehicles(UUID operationPlanId, List<UUID> vehicleIds) {
        String placeholders = vehicleIds.stream().map(id -> "?").collect(Collectors.joining(","));
        Object[] params = buildParams(operationPlanId, vehicleIds);
        return jdbcTemplate.query("""
                SELECT brs.id AS roster_student_id,
                       brs.class_name,
                       ovr.operation_vehicle_id,
                       CASE
                           WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL
                                AND NULLIF(TRIM(ov.external_label), '') IS NOT NULL
                               THEN TRIM(ov.external_label) || ' · ' || TRIM(ov.plate_number)
                           WHEN NULLIF(TRIM(ov.plate_number), '') IS NOT NULL THEN TRIM(ov.plate_number)
                           WHEN NULLIF(TRIM(ov.external_label), '') IS NOT NULL THEN TRIM(ov.external_label)
                           ELSE 'Xe chưa có nhãn'
                       END AS vehicle_label
                FROM operation_vehicle_rosters ovr
                JOIN booking_roster_students brs
                  ON brs.id = ovr.roster_student_id
                 AND brs.roster_status = 'ACTIVE'
                JOIN operation_vehicles ov ON ov.id = ovr.operation_vehicle_id
                WHERE ovr.active = true
                  AND ov.operation_plan_id = ?
                  AND ovr.operation_vehicle_id IN (%s)
                """.formatted(placeholders),
                (rs, rowNum) -> new VehicleStudentRow(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("class_name"),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label")),
                params);
    }

    private static Object[] buildParams(UUID operationPlanId, List<UUID> vehicleIds) {
        Object[] values = new Object[vehicleIds.size() + 1];
        values[0] = operationPlanId;
        for (int i = 0; i < vehicleIds.size(); i++) {
            values[i + 1] = vehicleIds.get(i);
        }
        return values;
    }

    public record VehicleStudentRow(UUID rosterStudentId, String className, UUID operationVehicleId, String vehicleLabel) {
    }
}
