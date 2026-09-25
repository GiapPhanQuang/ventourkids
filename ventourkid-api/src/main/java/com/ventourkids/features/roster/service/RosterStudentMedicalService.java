package com.ventourkids.features.roster.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.roster.dto.RosterStudentMedicalResponse;
import com.ventourkids.features.roster.dto.UpsertRosterMedicalRequest;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.MedicalSeverity;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.entity.RosterStudentMedical;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.RosterStudentMedicalRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationPlanRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RosterStudentMedicalService {

    private final RosterStudentMedicalRepository medicalRepository;
    private final BookingRosterStudentRepository studentRepository;
    private final OperationPlanRepository operationPlanRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;

    public RosterStudentMedicalService(
            RosterStudentMedicalRepository medicalRepository,
            BookingRosterStudentRepository studentRepository,
            OperationPlanRepository operationPlanRepository,
            OperationVehicleRosterRepository vehicleRosterRepository) {
        this.medicalRepository = medicalRepository;
        this.studentRepository = studentRepository;
        this.operationPlanRepository = operationPlanRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
    }

    @Transactional(readOnly = true)
    public List<RosterStudentMedicalResponse> listHealthFlags(UUID bookingId) {
        UUID planId = operationPlanRepository.findByBookingId(bookingId)
                .map(p -> p.getId())
                .orElse(null);
        if (planId == null) {
            return List.of();
        }
        Map<UUID, UUID> vehicleByStudent = vehicleRosterRepository
                .findByOperationPlanIdAndActiveTrue(planId).stream()
                .collect(Collectors.toMap(OperationVehicleRoster::getRosterStudentId,
                        OperationVehicleRoster::getOperationVehicleId, (a, b) -> a));

        List<BookingRosterStudent> withNotes = studentRepository
                .findWithNotesByOperationPlanIdAndStatus(planId, RosterStatus.ACTIVE).stream()
                .filter(s -> StringUtils.hasText(s.getNotes()))
                .toList();
        List<RosterStudentMedical> flaggedMedical = medicalRepository.findFlaggedByOperationPlanId(planId);

        Set<UUID> ids = new HashSet<>();
        withNotes.forEach(s -> ids.add(s.getId()));
        flaggedMedical.forEach(m -> ids.add(m.getRosterStudentId()));

        if (ids.isEmpty()) {
            return List.of();
        }

        Map<UUID, BookingRosterStudent> students = studentRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(BookingRosterStudent::getId, s -> s, (a, b) -> a));
        Map<UUID, RosterStudentMedical> medicalById = new HashMap<>();
        for (RosterStudentMedical m : flaggedMedical) {
            medicalById.put(m.getRosterStudentId(), m);
        }
        for (RosterStudentMedical extra : medicalRepository.findByRosterStudentIdIn(ids)) {
            medicalById.putIfAbsent(extra.getRosterStudentId(), extra);
        }

        List<RosterStudentMedicalResponse> out = new ArrayList<>();
        for (UUID id : ids) {
            BookingRosterStudent student = students.get(id);
            if (student == null || student.getRosterStatus() != RosterStatus.ACTIVE) {
                continue;
            }
            RosterStudentMedical medical = medicalById.get(id);
            out.add(toResponse(student, medical, vehicleByStudent.get(id)));
        }
        out.sort((a, b) -> {
            int sev = severityRank(b.severity()) - severityRank(a.severity());
            if (sev != 0) {
                return sev;
            }
            return String.valueOf(a.fullNameMasked()).compareToIgnoreCase(String.valueOf(b.fullNameMasked()));
        });
        return out;
    }

    @Transactional(readOnly = true)
    public RosterStudentMedicalResponse getForStudent(UUID rosterStudentId) {
        BookingRosterStudent student = studentRepository.findById(rosterStudentId)
                .orElseThrow(() -> new AppException("ROSTER_STUDENT_NOT_FOUND",
                        "Roster student not found", HttpStatus.NOT_FOUND));
        RosterStudentMedical medical = medicalRepository.findById(rosterStudentId).orElse(null);
        UUID vehicleId = vehicleRosterRepository
                .findByOperationPlanIdAndActiveTrue(student.getOperationPlanId()).stream()
                .filter(r -> rosterStudentId.equals(r.getRosterStudentId()))
                .map(OperationVehicleRoster::getOperationVehicleId)
                .findFirst()
                .orElse(null);
        return toResponse(student, medical, vehicleId);
    }

    @Transactional
    public RosterStudentMedicalResponse upsert(
            UUID rosterStudentId,
            UpsertRosterMedicalRequest request,
            UUID actorAccountId) {
        BookingRosterStudent student = studentRepository.findById(rosterStudentId)
                .orElseThrow(() -> new AppException("ROSTER_STUDENT_NOT_FOUND",
                        "Roster student not found", HttpStatus.NOT_FOUND));
        if (student.getRosterStatus() != RosterStatus.ACTIVE) {
            throw new AppException("ROSTER_STUDENT_INACTIVE",
                    "Only ACTIVE students can have medical profiles updated", HttpStatus.CONFLICT);
        }
        RosterStudentMedical row = medicalRepository.findById(rosterStudentId).orElseGet(() -> {
            RosterStudentMedical created = new RosterStudentMedical();
            created.setRosterStudentId(rosterStudentId);
            return created;
        });
        applyRequest(row, request);
        row.setUpdatedBy(actorAccountId);
        RosterStudentMedical saved = medicalRepository.save(row);
        return toResponse(student, saved, null);
    }

    /**
     * Parent medical note and danger level. Writes {@code food_allergies_encrypted}
     * and {@code severity}. Diet and emergency note on the same row stay in place.
     */
    @Transactional
    public void upsertParentMedicalNote(UUID rosterStudentId, String note, String severityRaw, UUID actorAccountId) {
        BookingRosterStudent student = studentRepository.findById(rosterStudentId)
                .orElseThrow(() -> new AppException("ROSTER_STUDENT_NOT_FOUND",
                        "Roster student not found", HttpStatus.NOT_FOUND));
        if (student.getRosterStatus() != RosterStatus.ACTIVE) {
            throw new AppException("ROSTER_STUDENT_INACTIVE",
                    "Only ACTIVE students can have medical profiles updated", HttpStatus.CONFLICT);
        }
        RosterStudentMedical row = medicalRepository.findById(rosterStudentId).orElseGet(() -> {
            RosterStudentMedical created = new RosterStudentMedical();
            created.setRosterStudentId(rosterStudentId);
            created.setSeverity(MedicalSeverity.NONE);
            return created;
        });
        row.setFoodAllergies(note);
        if (StringUtils.hasText(severityRaw)) {
            row.setSeverity(parseParentSeverity(severityRaw));
        }
        row.setUpdatedBy(actorAccountId);
        row.setHasMedicalCondition(inferHasMedicalCondition(row));
        medicalRepository.save(row);
    }

    /**
     * Upsert from roster import columns (food allergy / severity / diet). No-op when all blank.
     */
    @Transactional
    public void upsertFromImport(UUID rosterStudentId, String foodAllergies, String severityRaw,
            String dietaryRestrictions, UUID actorAccountId) {
        upsertBatchFromImport(List.of(new ImportMedicalRow(
                rosterStudentId, foodAllergies, severityRaw, dietaryRestrictions)), actorAccountId);
    }

    /**
     * Bulk medical upsert for import: one preload query + one {@code saveAll} instead of N find+save.
     */
    @Transactional
    public void upsertBatchFromImport(List<ImportMedicalRow> rows, UUID actorAccountId) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        List<ImportMedicalRow> actionable = new ArrayList<>();
        for (ImportMedicalRow row : rows) {
            if (row == null || row.rosterStudentId() == null) {
                continue;
            }
            boolean hasFood = StringUtils.hasText(row.foodAllergies());
            boolean hasDiet = StringUtils.hasText(row.dietaryRestrictions());
            MedicalSeverity severity = parseSeverity(row.severityRaw());
            if (!hasFood && !hasDiet && severity == MedicalSeverity.NONE) {
                continue;
            }
            actionable.add(row);
        }
        if (actionable.isEmpty()) {
            return;
        }

        Set<UUID> ids = actionable.stream().map(ImportMedicalRow::rosterStudentId).collect(Collectors.toSet());
        Map<UUID, RosterStudentMedical> existing = medicalRepository.findByRosterStudentIdIn(ids).stream()
                .collect(Collectors.toMap(RosterStudentMedical::getRosterStudentId, m -> m, (a, b) -> a));

        List<RosterStudentMedical> writes = new ArrayList<>(actionable.size());
        for (ImportMedicalRow importRow : actionable) {
            boolean hasFood = StringUtils.hasText(importRow.foodAllergies());
            boolean hasDiet = StringUtils.hasText(importRow.dietaryRestrictions());
            MedicalSeverity severity = parseSeverity(importRow.severityRaw());
            RosterStudentMedical row = existing.get(importRow.rosterStudentId());
            if (row == null) {
                row = new RosterStudentMedical();
                row.setRosterStudentId(importRow.rosterStudentId());
            }
            if (hasFood) {
                row.setFoodAllergies(importRow.foodAllergies());
            }
            if (hasDiet) {
                row.setDietaryRestrictions(importRow.dietaryRestrictions());
            }
            if (severity != MedicalSeverity.NONE || StringUtils.hasText(importRow.severityRaw())) {
                row.setSeverity(severity);
            } else if (hasFood && row.getSeverity() == MedicalSeverity.NONE) {
                row.setSeverity(MedicalSeverity.MEDIUM);
            }
            row.setHasMedicalCondition(row.isHasMedicalCondition()
                    || hasFood
                    || hasDiet
                    || row.getSeverity() != MedicalSeverity.NONE);
            row.setUpdatedBy(actorAccountId);
            writes.add(row);
        }
        medicalRepository.saveAll(writes);
    }

    public record ImportMedicalRow(
            UUID rosterStudentId,
            String foodAllergies,
            String severityRaw,
            String dietaryRestrictions) {
    }

    public long countCriticalWithFoodAllergy(UUID operationPlanId) {
        return medicalRepository.countByPlanAndSeverityWithFoodAllergy(
                operationPlanId, MedicalSeverity.CRITICAL);
    }

    private void applyRequest(RosterStudentMedical row, UpsertRosterMedicalRequest request) {
        if (request == null) {
            throw new AppException("MEDICAL_EMPTY", "Request body is required", HttpStatus.BAD_REQUEST);
        }
        row.setSeverity(request.severity());
        row.setFoodAllergies(request.foodAllergies());
        row.setOtherAllergies(request.otherAllergies());
        row.setChronicConditions(request.chronicConditions());
        row.setMedications(request.medications());
        row.setDietaryRestrictions(request.dietaryRestrictions());
        row.setEmergencyNote(request.emergencyNote());
        boolean inferred = Boolean.TRUE.equals(request.hasMedicalCondition()) || inferHasMedicalCondition(row);
        row.setHasMedicalCondition(inferred);
    }

    private static boolean inferHasMedicalCondition(RosterStudentMedical row) {
        return row.hasFoodAllergySignal()
                || StringUtils.hasText(row.getOtherAllergies())
                || StringUtils.hasText(row.getChronicConditions())
                || StringUtils.hasText(row.getMedications())
                || StringUtils.hasText(row.getDietaryRestrictions())
                || StringUtils.hasText(row.getEmergencyNote())
                || row.getSeverity() != MedicalSeverity.NONE;
    }

    private RosterStudentMedicalResponse toResponse(
            BookingRosterStudent student,
            RosterStudentMedical medical,
            UUID vehicleId) {
        if (medical == null) {
            return new RosterStudentMedicalResponse(
                    student.getId(),
                    student.getFullName(),
                    student.getFullNameMasked(),
                    student.getClassName(),
                    vehicleId,
                    false,
                    MedicalSeverity.NONE,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    student.getNotes(),
                    null);
        }
        return new RosterStudentMedicalResponse(
                student.getId(),
                student.getFullName(),
                student.getFullNameMasked(),
                student.getClassName(),
                vehicleId,
                medical.isHasMedicalCondition(),
                medical.getSeverity(),
                medical.getFoodAllergies(),
                medical.getOtherAllergies(),
                medical.getChronicConditions(),
                medical.getMedications(),
                medical.getDietaryRestrictions(),
                medical.getEmergencyNote(),
                student.getNotes(),
                medical.getUpdatedAt());
    }

    private static MedicalSeverity parseParentSeverity(String raw) {
        try {
            return MedicalSeverity.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return MedicalSeverity.NONE;
        }
    }

    private static MedicalSeverity parseSeverity(String raw) {
        if (!StringUtils.hasText(raw)) {
            return MedicalSeverity.NONE;
        }
        try {
            return MedicalSeverity.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            String normalized = raw.trim().toLowerCase();
            if (normalized.contains("critical") || normalized.contains("nguy") || normalized.contains("epipen")) {
                return MedicalSeverity.CRITICAL;
            }
            if (normalized.contains("high") || normalized.contains("cao") || normalized.contains("medium")) {
                return MedicalSeverity.MEDIUM;
            }
            if (normalized.contains("low") || normalized.contains("thấp") || normalized.contains("nhe")) {
                return MedicalSeverity.LOW;
            }
            return MedicalSeverity.MEDIUM;
        }
    }

    private static int severityRank(MedicalSeverity severity) {
        if (severity == null) {
            return 0;
        }
        return switch (severity) {
            case CRITICAL -> 4;
            case MEDIUM -> 3;
            case LOW -> 2;
            case NONE -> 1;
        };
    }
}
