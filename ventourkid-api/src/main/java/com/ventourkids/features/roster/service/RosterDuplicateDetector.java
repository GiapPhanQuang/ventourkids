package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterRowError;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Detects duplicate roster rows within an uploaded file and within the same operation plan.
 */
@Component
public class RosterDuplicateDetector {
    private final StudentIdentityService identityService;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;

    public RosterDuplicateDetector(StudentIdentityService identityService,
                                   BookingRosterStudentRepository bookingRosterStudentRepository) {
        this.identityService = identityService;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
    }

    public Optional<RosterRowError> duplicateInFile(UUID operationPlanId, UUID schoolId, RosterRow row, Set<String> seenKeys) {
        return duplicateInFile(identityService.rosterIdentityHash(operationPlanId, schoolId, row), row, seenKeys);
    }

    public Optional<RosterRowError> duplicateInFile(String rosterIdentityHash, RosterRow row, Set<String> seenKeys) {
        if (!seenKeys.add(rosterIdentityHash)) {
            return Optional.of(duplicateError(row));
        }
        return Optional.empty();
    }

    public Optional<RosterRowError> duplicateInOperationPlan(UUID operationPlanId, UUID schoolId, RosterRow row) {
        if (findExistingActive(operationPlanId, schoolId, row).isPresent()) {
            return Optional.of(duplicateError(row));
        }
        return Optional.empty();
    }

    public Optional<BookingRosterStudent> findExistingActive(UUID operationPlanId, UUID schoolId, RosterRow row) {
        String rosterIdentityHash = identityService.rosterIdentityHash(operationPlanId, schoolId, row);
        Optional<BookingRosterStudent> byIdentity =
                bookingRosterStudentRepository.findFirstByOperationPlan_IdAndRosterIdentityHashAndRosterStatus(
                        operationPlanId, rosterIdentityHash, RosterStatus.ACTIVE);
        if (byIdentity.isPresent()) {
            return byIdentity;
        }
        String studentCodeHash = identityService.studentCodeHash(schoolId, row);
        if (studentCodeHash == null) {
            return Optional.empty();
        }
        return bookingRosterStudentRepository.findFirstByOperationPlan_IdAndStudentCodeHashAndRosterStatus(
                operationPlanId, studentCodeHash, RosterStatus.ACTIVE);
    }

    public ExistingRosterIndex loadExistingActive(UUID operationPlanId) {
        List<BookingRosterStudentRepository.ExistingRosterKey> activeRows =
                bookingRosterStudentRepository.findActiveRosterKeysByOperationPlanId(operationPlanId, RosterStatus.ACTIVE);
        Map<String, UUID> byIdentityHash = new HashMap<>();
        Map<String, UUID> byStudentCodeHash = new HashMap<>();
        for (BookingRosterStudentRepository.ExistingRosterKey row : activeRows) {
            byIdentityHash.put(row.getRosterIdentityHash(), row.getId());
            if (row.getStudentCodeHash() != null) {
                byStudentCodeHash.put(row.getStudentCodeHash(), row.getId());
            }
        }
        return new ExistingRosterIndex(byIdentityHash, byStudentCodeHash);
    }

    private RosterRowError duplicateError(RosterRow row) {
        return new RosterRowError(row.rowNumber(), "student", RosterErrorCode.ROSTER_DUPLICATE_STUDENT,
                "Student is duplicated in this operation plan roster");
    }

    public record ExistingRosterIndex(
            Map<String, UUID> byIdentityHash,
            Map<String, UUID> byStudentCodeHash) {
        public static ExistingRosterIndex empty() {
            return new ExistingRosterIndex(Map.of(), Map.of());
        }

        public Optional<UUID> find(String rosterIdentityHash, String studentCodeHash) {
            UUID byIdentity = byIdentityHash.get(rosterIdentityHash);
            if (byIdentity != null) {
                return Optional.of(byIdentity);
            }
            if (studentCodeHash == null) {
                return Optional.empty();
            }
            return Optional.ofNullable(byStudentCodeHash.get(studentCodeHash));
        }
    }
}
