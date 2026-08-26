package com.ventourkids.features.attendance.service;

import com.ventourkids.features.attendance.dto.FieldAllergyAlertResponse;
import com.ventourkids.features.attendance.repository.FieldAllergyAlertJdbcRepository;
import com.ventourkids.features.attendance.repository.FieldAllergyAlertJdbcRepository.VehicleStudentRow;
import com.ventourkids.features.roster.entity.RosterStudentMedical;
import com.ventourkids.features.roster.repository.RosterStudentMedicalRepository;
import com.ventourkids.features.roster.service.RosterStudentNameResolver;
import lombok.RequiredArgsConstructor;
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
    private final FieldAllergyAlertJdbcRepository fieldAllergyAlertJdbcRepository;
    private final RosterStudentMedicalRepository medicalRepository;
    private final RosterStudentNameResolver rosterStudentNameResolver;

    @Transactional(readOnly = true)
    public List<FieldAllergyAlertResponse> listForAssignedVehicles(UUID actorId, UUID operationPlanId) {
        List<UUID> vehicleIds = findAssignedVehicleIds(actorId, operationPlanId);
        if (vehicleIds.isEmpty()) {
            return List.of();
        }

        List<VehicleStudentRow> students =
                fieldAllergyAlertJdbcRepository.findStudentsOnVehicles(operationPlanId, vehicleIds);

        if (students.isEmpty()) {
            return List.of();
        }
        Map<UUID, RosterStudentMedical> medicalByStudentId = medicalRepository
                .findByRosterStudentIdIn(students.stream().map(VehicleStudentRow::rosterStudentId).toList())
                .stream()
                .filter(medical -> StringUtils.hasText(medical.getFoodAllergies()))
                .collect(Collectors.toMap(RosterStudentMedical::getRosterStudentId, medical -> medical));
        Map<UUID, String> names = rosterStudentNameResolver.resolveByRosterStudentIds(medicalByStudentId.keySet());

        List<FieldAllergyAlertResponse> response = new ArrayList<>();
        for (VehicleStudentRow student : students) {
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
        return fieldAllergyAlertJdbcRepository.findAssignedVehicleIds(actorId, operationPlanId);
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
}
