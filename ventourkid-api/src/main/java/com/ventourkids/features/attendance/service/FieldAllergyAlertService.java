package com.ventourkids.features.attendance.service;

import com.ventourkids.features.attendance.dto.FieldAllergyAlertResponse;
import com.ventourkids.features.roster.entity.RosterStudentMedical;
import com.ventourkids.features.roster.repository.RosterStudentMedicalRepository;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Read-only food-allergy list for field staff, never for arbitrary tour vehicles. */
@Service
@RequiredArgsConstructor
public class FieldAllergyAlertService {
    private final JdbcTemplate jdbcTemplate;
    private final RosterStudentMedicalRepository medicalRepository;
    private final RosterStudentNameResolver rosterStudentNameResolver;

    @Transactional(readOnly = true)
    public List<FieldAllergyAlertResponse> listForAssignedVehicles(UUID actorId, UUID operationPlanId) {
        List<UUID> vehicleIds = findAssignedVehicleIds(actorId, operationPlanId);
        if (vehicleIds.isEmpty()) {
            return List.of();
        }

        String placeholders = vehicleIds.stream().map(id -> "?").collect(Collectors.joining(","));
        List<VehicleStudent> students = jdbcTemplate.query("""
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
                (rs, rowNum) -> new VehicleStudent(
                        rs.getObject("roster_student_id", UUID.class),
                        rs.getString("class_name"),
                        rs.getObject("operation_vehicle_id", UUID.class),
                        rs.getString("vehicle_label")),
                concat(operationPlanId, vehicleIds));

        if (students.isEmpty()) {
            return List.of();
        }
        Map<UUID, RosterStudentMedical> medicalByStudentId = medicalRepository
                .findByRosterStudentIdIn(students.stream().map(VehicleStudent::rosterStudentId).toList())
                .stream()
                .filter(medical -> StringUtils.hasText(medical.getFoodAllergies()))
                .collect(Collectors.toMap(RosterStudentMedical::getRosterStudentId, medical -> medical));
        Map<UUID, String> names = rosterStudentNameResolver.resolveByRosterStudentIds(medicalByStudentId.keySet());

        List<FieldAllergyAlertResponse> response = new ArrayList<>();
        for (VehicleStudent student : students) {
            RosterStudentMedical medical = medicalByStudentId.get(student.rosterStudentId());
            if (medical == null) {
                continue;
            }
            response.add(new FieldAllergyAlertResponse(
                    student.rosterStudentId(),
                    names.getOrDefault(student.rosterStudentId(), "Học sinh"),
                    student.className(),
                    student.operationVehicleId(),
                    student.vehicleLabel(),
                    medical.getSeverity(),
                    medical.getFoodAllergies(),
                    medical.getDietaryRestrictions(),
                    medical.getEmergencyNote()));
        }
        response.sort(Comparator
                .comparing(FieldAllergyAlertResponse::vehicleLabel, Comparator.nullsLast(String::compareToIgnoreCase))
                .thenComparing(row -> severityRank(row.severity()))
                .thenComparing(FieldAllergyAlertResponse::fullName, Comparator.nullsLast(String::compareToIgnoreCase)));
        return response;
    }

    private List<UUID> findAssignedVehicleIds(UUID actorId, UUID operationPlanId) {
        if (actorId == null || operationPlanId == null) {
            return List.of();
        }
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

    private static Object[] concat(UUID operationPlanId, List<UUID> vehicleIds) {
        Object[] values = new Object[vehicleIds.size() + 1];
        values[0] = operationPlanId;
        for (int i = 0; i < vehicleIds.size(); i++) {
            values[i + 1] = vehicleIds.get(i);
        }
        return values;
    }

    private static int severityRank(com.ventourkids.features.roster.entity.MedicalSeverity severity) {
        if (severity == null) return 4;
        return switch (severity) {
            case CRITICAL -> 0;
            case MEDIUM -> 1;
            case LOW -> 2;
            case NONE -> 3;
        };
    }

    private record VehicleStudent(UUID rosterStudentId, String className, UUID operationVehicleId, String vehicleLabel) {
    }
}
