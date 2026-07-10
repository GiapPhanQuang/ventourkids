package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterRowError;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import org.springframework.stereotype.Component;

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
        String rosterIdentityHash = identityService.rosterIdentityHash(bookingId, schoolId, row);
        if (bookingRosterStudentRepository.existsByBooking_IdAndRosterIdentityHashAndRosterStatus(
                bookingId, rosterIdentityHash, RosterStatus.ACTIVE)) {
            return Optional.of(duplicateError(row));
        }
        String studentCodeHash = identityService.studentCodeHash(schoolId, row);
        if (studentCodeHash != null && bookingRosterStudentRepository.existsByBooking_IdAndStudentCodeHashAndRosterStatus(
                bookingId, studentCodeHash, RosterStatus.ACTIVE)) {
            return Optional.of(duplicateError(row));
        }
        return Optional.empty();
    }

    private RosterRowError duplicateError(RosterRow row) {
        return new RosterRowError(row.rowNumber(), "student", RosterErrorCode.ROSTER_DUPLICATE_STUDENT,
                "Student is duplicated in this booking roster");
    }
}
