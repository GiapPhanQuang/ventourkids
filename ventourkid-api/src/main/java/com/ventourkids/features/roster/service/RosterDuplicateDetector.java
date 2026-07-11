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
 * Detects duplicate roster rows within an uploaded file and within the same booking.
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

    public Optional<RosterRowError> duplicateInFile(UUID bookingId, UUID schoolId, RosterRow row, Set<String> seenKeys) {
        String key = identityService.rosterIdentityHash(bookingId, schoolId, row);
        if (!seenKeys.add(key)) {
            return Optional.of(duplicateError(row));
        }
        return Optional.empty();
    }

    public Optional<RosterRowError> duplicateInBooking(UUID bookingId, UUID schoolId, RosterRow row) {
        if (findExistingActive(bookingId, schoolId, row).isPresent()) {
            return Optional.of(duplicateError(row));
        }
        return Optional.empty();
    }

    public Optional<BookingRosterStudent> findExistingActive(UUID bookingId, UUID schoolId, RosterRow row) {
        String rosterIdentityHash = identityService.rosterIdentityHash(bookingId, schoolId, row);
        Optional<BookingRosterStudent> byIdentity =
                bookingRosterStudentRepository.findFirstByBooking_IdAndRosterIdentityHashAndRosterStatus(
                        bookingId, rosterIdentityHash, RosterStatus.ACTIVE);
        if (byIdentity.isPresent()) {
            return byIdentity;
        }
        String studentCodeHash = identityService.studentCodeHash(schoolId, row);
        if (studentCodeHash == null) {
            return Optional.empty();
        }
        return bookingRosterStudentRepository.findFirstByBooking_IdAndStudentCodeHashAndRosterStatus(
                bookingId, studentCodeHash, RosterStatus.ACTIVE);
    }

    public ExistingRosterIndex loadExistingActive(UUID bookingId) {
        List<BookingRosterStudent> activeRows =
                bookingRosterStudentRepository.findByBooking_IdAndRosterStatus(bookingId, RosterStatus.ACTIVE);
        Map<String, BookingRosterStudent> byIdentityHash = new HashMap<>();
        Map<String, BookingRosterStudent> byStudentCodeHash = new HashMap<>();
        for (BookingRosterStudent row : activeRows) {
            byIdentityHash.put(row.getRosterIdentityHash(), row);
            if (row.getStudentCodeHash() != null) {
                byStudentCodeHash.put(row.getStudentCodeHash(), row);
            }
        }
        return new ExistingRosterIndex(byIdentityHash, byStudentCodeHash);
    }

    private RosterRowError duplicateError(RosterRow row) {
        return new RosterRowError(row.rowNumber(), "student", RosterErrorCode.ROSTER_DUPLICATE_STUDENT,
                "Student is duplicated in this booking roster");
    }

    public record ExistingRosterIndex(
            Map<String, BookingRosterStudent> byIdentityHash,
            Map<String, BookingRosterStudent> byStudentCodeHash) {
        public static ExistingRosterIndex empty() {
            return new ExistingRosterIndex(Map.of(), Map.of());
        }

        public Optional<BookingRosterStudent> find(String rosterIdentityHash, String studentCodeHash) {
            BookingRosterStudent byIdentity = byIdentityHash.get(rosterIdentityHash);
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
