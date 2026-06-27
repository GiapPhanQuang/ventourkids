package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterRowError;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.StudentRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Detects duplicate students within the uploaded file and against an existing booking roster.
 */
@Component
public class RosterDuplicateDetector {
    private final StudentIdentityService identityService;
    private final StudentRepository studentRepository;
    private final BookingRosterStudentRepository bookingRosterStudentRepository;

    /**
     * Creates a duplicate detector.
     *
     * @param identityService                identity key service
     * @param studentRepository              student repository
     * @param bookingRosterStudentRepository booking roster repository
     */
    public RosterDuplicateDetector(StudentIdentityService identityService, StudentRepository studentRepository,
                                   BookingRosterStudentRepository bookingRosterStudentRepository) {
        this.identityService = identityService;
        this.studentRepository = studentRepository;
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
    }

    /**
     * Checks whether the row duplicates an earlier row in the same file.
     *
     * @param schoolId school identifier
     * @param row      parsed row
     * @param seenKeys mutable set of previous duplicate keys
     * @return duplicate row error when duplicate
     */
    public Optional<RosterRowError> duplicateInFile(UUID schoolId, RosterRow row, Set<String> seenKeys) {
        String key = identityService.duplicateKey(schoolId, row);
        if (!seenKeys.add(key)) {
            return Optional.of(duplicateError(row));
        }
        return Optional.empty();
    }

    /**
     * Checks whether the row already exists in the booking roster.
     *
     * @param bookingId booking identifier
     * @param schoolId  school identifier
     * @param row       parsed row
     * @return duplicate row error when duplicate
     */
    public Optional<RosterRowError> duplicateInBooking(UUID bookingId, UUID schoolId, RosterRow row) {
        Optional<Student> existing = existingStudent(schoolId, row);
        if (existing.isPresent() && bookingRosterStudentRepository.existsByBookingIdAndStudentId(bookingId, existing.get().getId())) {
            return Optional.of(duplicateError(row));
        }
        return Optional.empty();
    }

    private Optional<Student> existingStudent(UUID schoolId, RosterRow row) {
        if (row.studentCode() != null && !row.studentCode().isBlank()) {
            Optional<Student> byCode = studentRepository.findBySchoolIdAndStudentCode(schoolId, row.studentCode().trim());
            if (byCode.isPresent()) {
                return byCode;
            }
        }
        return studentRepository.findBySchoolIdAndIdentityHash(schoolId, identityService.identityHash(schoolId, row));
    }

    private RosterRowError duplicateError(RosterRow row) {
        return new RosterRowError(row.rowNumber(), "student", RosterErrorCode.ROSTER_DUPLICATE_STUDENT,
                "Student is duplicated");
    }
}
