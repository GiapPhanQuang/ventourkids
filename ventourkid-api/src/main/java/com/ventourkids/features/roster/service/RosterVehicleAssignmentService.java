package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationVehicle;
import com.ventourkids.management.operationplan.entity.OperationVehicleRoster;
import com.ventourkids.management.operationplan.repository.OperationVehicleRepository;
import com.ventourkids.management.operationplan.repository.OperationVehicleRosterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ensures operation vehicles from school bus labels and assigns roster people after import.
 * Hot path uses bulk preload + {@code saveAll} to avoid N+1 SELECTs/saves.
 */
@Service
public class RosterVehicleAssignmentService {

    private static final Pattern SEAT_CAPACITY_IN_TYPE = Pattern.compile("\\b(\\d{1,3})\\s*ch(?:o|ỗ)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);

    private static final String DEFAULT_VEHICLE_TYPE = "Xe 45 chỗ";

    private final OperationVehicleRepository vehicleRepository;
    private final OperationVehicleRosterRepository vehicleRosterRepository;
    private final BookingRosterStudentRepository rosterStudentRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;

    public RosterVehicleAssignmentService(
            OperationVehicleRepository vehicleRepository,
            OperationVehicleRosterRepository vehicleRosterRepository,
            BookingRosterStudentRepository rosterStudentRepository,
            BookingRosterAccompanyingRepository accompanyingRepository) {
        this.vehicleRepository = vehicleRepository;
        this.vehicleRosterRepository = vehicleRosterRepository;
        this.rosterStudentRepository = rosterStudentRepository;
        this.accompanyingRepository = accompanyingRepository;
    }

    public record LabeledPerson(UUID id, String rawVehicleLabel, String vehicleType) {
        public LabeledPerson(UUID id, String rawVehicleLabel) {
            this(id, rawVehicleLabel, null);
        }
    }

    public record ClassVehicleMapping(String className, String rawVehicleLabel, String vehicleType) {
    }

    public record AssignmentResult(
            int vehiclesCreated,
            int vehiclesRemoved,
            int vehicleAssignmentsApplied,
            List<String> vehicleLabelWarnings) {
        public AssignmentResult(int vehiclesCreated, int vehicleAssignmentsApplied, List<String> vehicleLabelWarnings) {
            this(vehiclesCreated, 0, vehicleAssignmentsApplied, vehicleLabelWarnings);
        }
    }

    /** Clears active student-to-vehicle rows before a roster REPLACE creates new student IDs. */
    @Transactional
    public void clearActiveStudentAssignments(UUID planId, Instant unassignedAt) {
        List<OperationVehicleRoster> active = vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(planId);
        active.forEach(assignment -> assignment.unassign(unassignedAt));
        if (!active.isEmpty()) {
            vehicleRosterRepository.saveAll(active);
        }
    }

    @Transactional
    public AssignmentResult applyFromImport(
            UUID planId,
            UUID actorAccountId,
            List<LabeledPerson> students,
            List<LabeledPerson> accompanying,
            List<ClassVehicleMapping> classMappings) {
        List<String> warnings = new ArrayList<>();
        Map<String, OperationVehicle> vehiclesByCanonical = indexExistingVehicles(planId);

        List<LabeledPerson> studentList = students == null ? List.of() : students;
        List<LabeledPerson> adultList = accompanying == null ? List.of() : accompanying;
        List<ClassVehicleMapping> mappings = classMappings == null ? List.of() : classMappings;

        Set<String> referencedCanonicals = collectReferencedCanonicals(studentList, adultList, mappings);

        List<OperationVehicle> vehiclesToCreate = new ArrayList<>();
        LinkedHashSet<OperationVehicle> vehiclesToUpdate = new LinkedHashSet<>();
        createdVehiclesFromLabels(
                planId,
                studentList,
                adultList,
                mappings,
                vehiclesByCanonical,
                vehiclesToCreate,
                vehiclesToUpdate,
                warnings);
        if (!vehiclesToCreate.isEmpty()) {
            vehicleRepository.saveAll(vehiclesToCreate);
        }
        if (!vehiclesToUpdate.isEmpty()) {
            vehicleRepository.saveAll(new ArrayList<>(vehiclesToUpdate));
        }

        Map<UUID, OperationVehicleRoster> existingByStudentId = indexExistingAssignments(planId);
        List<OperationVehicleRoster> assignmentWrites = new ArrayList<>();
        Set<UUID> assignedStudentIds = new LinkedHashSet<>();
        Instant now = Instant.now();

        int assigned = 0;
        for (LabeledPerson person : studentList) {
            OperationVehicle vehicle = resolveVehicle(person, vehiclesByCanonical, warnings, false);
            if (vehicle == null) {
                continue;
            }
            if (queueStudentAssignment(planId, actorAccountId, person.id(), vehicle.getId(),
                    existingByStudentId, assignmentWrites, now)) {
                assigned++;
                assignedStudentIds.add(person.id());
            }
        }

        assigned += assignAccompanyingBulk(adultList, vehiclesByCanonical, warnings);

        if (!mappings.isEmpty()) {
            assigned += applyClassMappings(planId, actorAccountId, mappings, vehiclesByCanonical,
                    assignedStudentIds, existingByStudentId, assignmentWrites, now);
        }

        if (!assignmentWrites.isEmpty()) {
            vehicleRosterRepository.saveAll(assignmentWrites);
        }

        int removed = pruneVehiclesNotReferenced(planId, referencedCanonicals, now);

        return new AssignmentResult(vehiclesToCreate.size(), removed, assigned, List.copyOf(warnings));
    }

    private Set<String> collectReferencedCanonicals(
            List<LabeledPerson> students,
            List<LabeledPerson> accompanying,
            List<ClassVehicleMapping> classMappings) {
        Set<String> referenced = new LinkedHashSet<>();
        for (LabeledPerson person : students) {
            addReferencedCanonical(person.rawVehicleLabel(), referenced);
        }
        for (LabeledPerson person : accompanying) {
            addReferencedCanonical(person.rawVehicleLabel(), referenced);
        }
        for (ClassVehicleMapping mapping : classMappings) {
            addReferencedCanonical(mapping.rawVehicleLabel(), referenced);
        }
        return referenced;
    }

    private void addReferencedCanonical(String rawLabel, Set<String> referenced) {
        if (!StringUtils.hasText(rawLabel)) {
            return;
        }
        String canonical = SchoolBusLabelNormalizer.canonicalize(rawLabel);
        if (canonical != null) {
            referenced.add(canonical);
        }
    }

    /**
     * When the import file references at least one bus label, drop plan vehicles that are no longer
     * in the file (including unlabeled manual "Thêm xe" rows).
     */
    private int pruneVehiclesNotReferenced(UUID planId, Set<String> referencedCanonicals, Instant now) {
        if (referencedCanonicals.isEmpty()) {
            return 0;
        }
        List<OperationVehicle> existing = vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId);
        List<OperationVehicle> obsolete = new ArrayList<>();
        for (OperationVehicle vehicle : existing) {
            String canonical = StringUtils.hasText(vehicle.getExternalLabel())
                    ? SchoolBusLabelNormalizer.canonicalize(vehicle.getExternalLabel())
                    : null;
            if (canonical == null || !referencedCanonicals.contains(canonical)) {
                obsolete.add(vehicle);
            }
        }
        if (obsolete.isEmpty()) {
            return 0;
        }
        Set<UUID> obsoleteIds = new LinkedHashSet<>();
        for (OperationVehicle vehicle : obsolete) {
            if (vehicle.getId() != null) {
                obsoleteIds.add(vehicle.getId());
            }
        }
        if (obsoleteIds.isEmpty()) {
            return 0;
        }

        List<OperationVehicleRoster> active = vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(planId);
        List<OperationVehicleRoster> toUnassign = active.stream()
                .filter(row -> obsoleteIds.contains(row.getOperationVehicleId()))
                .toList();
        if (!toUnassign.isEmpty()) {
            toUnassign.forEach(row -> row.unassign(now));
            vehicleRosterRepository.saveAll(toUnassign);
        }

        List<BookingRosterAccompanying> adults =
                accompanyingRepository.findByOperationPlan_Id(planId);
        List<BookingRosterAccompanying> dirtyAdults = new ArrayList<>();
        for (BookingRosterAccompanying adult : adults) {
            if (adult.getOperationVehicleId() != null && obsoleteIds.contains(adult.getOperationVehicleId())) {
                adult.setOperationVehicleId(null);
                dirtyAdults.add(adult);
            }
        }
        if (!dirtyAdults.isEmpty()) {
            accompanyingRepository.saveAll(dirtyAdults);
        }

        vehicleRepository.deleteAll(obsolete);
        return obsolete.size();
    }

    private void createdVehiclesFromLabels(
            UUID planId,
            List<LabeledPerson> students,
            List<LabeledPerson> accompanying,
            List<ClassVehicleMapping> classMappings,
            Map<String, OperationVehicle> vehiclesByCanonical,
            List<OperationVehicle> vehiclesToCreate,
            Set<OperationVehicle> vehiclesToUpdate,
            List<String> warnings) {
        List<LabeledPerson> allLabeled = new ArrayList<>(students.size() + accompanying.size());
        allLabeled.addAll(students);
        allLabeled.addAll(accompanying);
        for (LabeledPerson person : allLabeled) {
            if (!StringUtils.hasText(person.rawVehicleLabel())) {
                continue;
            }
            String canonical = SchoolBusLabelNormalizer.canonicalize(person.rawVehicleLabel());
            if (canonical == null) {
                warnings.add("Không nhận diện được nhãn xe: \"" + person.rawVehicleLabel().trim() + "\"");
                continue;
            }
            if (vehiclesByCanonical.containsKey(canonical)) {
                OperationVehicle existing = vehiclesByCanonical.get(canonical);
                if (applyVehicleTypeFromImport(existing, person.vehicleType())) {
                    vehiclesToUpdate.add(existing);
                }
                continue;
            }
            String type = StringUtils.hasText(person.vehicleType())
                    ? person.vehicleType().trim()
                    : DEFAULT_VEHICLE_TYPE;
            OperationVehicle vehicle = newVehicle(planId, canonical, type);
            vehiclesByCanonical.put(canonical, vehicle);
            vehiclesToCreate.add(vehicle);
        }
        for (ClassVehicleMapping mapping : classMappings) {
            String canonical = SchoolBusLabelNormalizer.canonicalize(mapping.rawVehicleLabel());
            if (canonical == null) {
                warnings.add("Sheet phân công: không nhận diện xe \"" + mapping.rawVehicleLabel() + "\"");
                continue;
            }
            if (vehiclesByCanonical.containsKey(canonical)) {
                OperationVehicle existing = vehiclesByCanonical.get(canonical);
                if (applyVehicleTypeFromImport(existing, mapping.vehicleType())) {
                    vehiclesToUpdate.add(existing);
                }
                continue;
            }
            String type = StringUtils.hasText(mapping.vehicleType())
                    ? mapping.vehicleType().trim()
                    : DEFAULT_VEHICLE_TYPE;
            OperationVehicle vehicle = newVehicle(planId, canonical, type);
            vehiclesByCanonical.put(canonical, vehicle);
            vehiclesToCreate.add(vehicle);
        }
    }

    private int applyClassMappings(
            UUID planId,
            UUID actorAccountId,
            List<ClassVehicleMapping> classMappings,
            Map<String, OperationVehicle> vehiclesByCanonical,
            Set<UUID> alreadyAssignedFromFile,
            Map<UUID, OperationVehicleRoster> existingByStudentId,
            List<OperationVehicleRoster> assignmentWrites,
            Instant now) {
        Map<String, OperationVehicle> classToVehicle = new HashMap<>();
        for (ClassVehicleMapping mapping : classMappings) {
            String canonical = SchoolBusLabelNormalizer.canonicalize(mapping.rawVehicleLabel());
            if (canonical == null) {
                continue;
            }
            OperationVehicle vehicle = vehiclesByCanonical.get(canonical);
            if (vehicle == null) {
                continue;
            }
            for (String classToken : splitClasses(mapping.className())) {
                classToVehicle.put(classToken.toLowerCase(Locale.ROOT), vehicle);
            }
        }
        if (classToVehicle.isEmpty()) {
            return 0;
        }

        int assigned = 0;
        for (BookingRosterStudentRepository.ActiveClassKey student
                : rosterStudentRepository.findActiveClassKeysByOperationPlanId(planId, RosterStatus.ACTIVE)) {
            if (alreadyAssignedFromFile.contains(student.getId())) {
                continue;
            }
            String classKey = student.getClassName() == null
                    ? ""
                    : student.getClassName().trim().toLowerCase(Locale.ROOT);
            OperationVehicle vehicle = classToVehicle.get(classKey);
            if (vehicle == null) {
                continue;
            }
            if (queueStudentAssignment(planId, actorAccountId, student.getId(), vehicle.getId(),
                    existingByStudentId, assignmentWrites, now)) {
                assigned++;
            }
        }
        return assigned;
    }

    private static List<String> splitClasses(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String[] parts = raw.split("[;,+|/]+");
        List<String> out = new ArrayList<>();
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                out.add(trimmed);
            }
        }
        return out;
    }

    private OperationVehicle resolveVehicle(
            LabeledPerson person,
            Map<String, OperationVehicle> vehiclesByCanonical,
            List<String> warnings,
            boolean accompanying) {
        if (!StringUtils.hasText(person.rawVehicleLabel())) {
            return null;
        }
        String canonical = SchoolBusLabelNormalizer.canonicalize(person.rawVehicleLabel());
        if (canonical == null) {
            return null;
        }
        OperationVehicle vehicle = vehiclesByCanonical.get(canonical);
        if (vehicle == null) {
            if (accompanying) {
                warnings.add("Không tìm thấy xe cho người đi kèm (nhãn \"" + person.rawVehicleLabel() + "\")");
            } else {
                warnings.add("Không tìm thấy xe cho nhãn \"" + person.rawVehicleLabel() + "\"");
            }
        }
        return vehicle;
    }

    private boolean queueStudentAssignment(
            UUID planId,
            UUID actorAccountId,
            UUID studentId,
            UUID vehicleId,
            Map<UUID, OperationVehicleRoster> existingByStudentId,
            List<OperationVehicleRoster> assignmentWrites,
            Instant now) {
        OperationVehicleRoster existing = existingByStudentId.get(studentId);
        if (existing != null && vehicleId.equals(existing.getOperationVehicleId())) {
            return false;
        }
        if (existing == null) {
            OperationVehicleRoster created = new OperationVehicleRoster(planId, vehicleId, studentId, actorAccountId);
            existingByStudentId.put(studentId, created);
            assignmentWrites.add(created);
        } else {
            existing.reassign(vehicleId, actorAccountId, now);
            assignmentWrites.add(existing);
        }
        return true;
    }

    private int assignAccompanyingBulk(
            List<LabeledPerson> accompanying,
            Map<String, OperationVehicle> vehiclesByCanonical,
            List<String> warnings) {
        if (accompanying.isEmpty()) {
            return 0;
        }
        List<UUID> ids = accompanying.stream()
                .filter(p -> StringUtils.hasText(p.rawVehicleLabel()))
                .map(LabeledPerson::id)
                .toList();
        if (ids.isEmpty()) {
            return 0;
        }
        Map<UUID, BookingRosterAccompanying> adultsById = new HashMap<>();
        for (BookingRosterAccompanying adult : accompanyingRepository.findAllById(ids)) {
            adultsById.put(adult.getId(), adult);
        }
        List<BookingRosterAccompanying> dirty = new ArrayList<>();
        int assigned = 0;
        for (LabeledPerson person : accompanying) {
            OperationVehicle vehicle = resolveVehicle(person, vehiclesByCanonical, warnings, true);
            if (vehicle == null) {
                continue;
            }
            BookingRosterAccompanying adult = adultsById.get(person.id());
            if (adult == null) {
                continue;
            }
            if (vehicle.getId().equals(adult.getOperationVehicleId())) {
                continue;
            }
            adult.setOperationVehicleId(vehicle.getId());
            dirty.add(adult);
            assigned++;
        }
        if (!dirty.isEmpty()) {
            accompanyingRepository.saveAll(dirty);
        }
        return assigned;
    }

    private Map<String, OperationVehicle> indexExistingVehicles(UUID planId) {
        Map<String, OperationVehicle> map = new LinkedHashMap<>();
        for (OperationVehicle vehicle : vehicleRepository.findByOperationPlanIdOrderByCreatedAtAsc(planId)) {
            if (!StringUtils.hasText(vehicle.getExternalLabel())) {
                continue;
            }
            String canonical = SchoolBusLabelNormalizer.canonicalize(vehicle.getExternalLabel());
            if (canonical != null) {
                map.putIfAbsent(canonical, vehicle);
            }
        }
        return map;
    }

    private Map<UUID, OperationVehicleRoster> indexExistingAssignments(UUID planId) {
        Map<UUID, OperationVehicleRoster> map = new HashMap<>();
        for (OperationVehicleRoster row : vehicleRosterRepository.findByOperationPlanIdAndActiveTrue(planId)) {
            map.putIfAbsent(row.getRosterStudentId(), row);
        }
        return map;
    }

    private OperationVehicle newVehicle(UUID planId, String canonical, String vehicleType) {
        OperationVehicle vehicle = new OperationVehicle();
        vehicle.setOperationPlanId(planId);
        vehicle.setExternalLabel(SchoolBusLabelNormalizer.displayLabel(canonical));
        applyVehicleTypeFromImport(vehicle, vehicleType);
        return vehicle;
    }

    /**
     * Applies "Loại Xe" from the import file (e.g. "Xe 16 chỗ") onto an existing or new vehicle.
     * Re-import with the same bus label must overwrite type/capacity so UI does not keep the old bus.
     *
     * @return true when the entity was mutated
     */
    private boolean applyVehicleTypeFromImport(OperationVehicle vehicle, String vehicleType) {
        if (vehicle == null || !StringUtils.hasText(vehicleType)) {
            return false;
        }
        String trimmed = vehicleType.trim();
        boolean changed = false;
        if (!trimmed.equals(vehicle.getVehicleType())) {
            vehicle.setVehicleType(trimmed);
            changed = true;
        }
        Integer capacity = parseSeatCapacity(trimmed);
        if (capacity != null && !capacity.equals(vehicle.getSeatCapacity())) {
            vehicle.setSeatCapacity(capacity);
            changed = true;
        }
        return changed;
    }

    /** Extracts capacity from a Vietnamese type label, for example "Xe 45 chỗ". */
    private static Integer parseSeatCapacity(String vehicleType) {
        if (!StringUtils.hasText(vehicleType)) {
            return null;
        }
        Matcher matcher = SEAT_CAPACITY_IN_TYPE.matcher(vehicleType.trim());
        if (!matcher.find()) {
            return null;
        }
        int capacity = Integer.parseInt(matcher.group(1));
        return capacity > 0 ? capacity : null;
    }
}
