package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.StudentRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RosterDuplicateDetectorTest {
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final BookingRosterStudentRepository bookingRosterStudentRepository = mock(BookingRosterStudentRepository.class);
    private final RosterDuplicateDetector detector = new RosterDuplicateDetector(
            new StudentIdentityService(), studentRepository, bookingRosterStudentRepository);

    @Test
    void detectsDuplicateWithinSameFile() {
        UUID schoolId = UUID.randomUUID();
        RosterRow row = row("S001");
        HashSet<String> seen = new HashSet<>();

        assertThat(detector.duplicateInFile(schoolId, row, seen)).isEmpty();
        assertThat(detector.duplicateInFile(schoolId, row, seen))
                .get()
                .extracting("code")
                .isEqualTo(RosterErrorCode.ROSTER_DUPLICATE_STUDENT);
    }

    @Test
    void detectsDuplicateAgainstExistingBookingRoster() {
        UUID bookingId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        Student student = new Student(schoolId, "S001", "Student", LocalDate.of(2015, 1, 1),
                null, null, "0901234567", "hash");
        when(studentRepository.findBySchoolIdAndStudentCode(any(), any())).thenReturn(Optional.of(student));
        when(bookingRosterStudentRepository.existsByBookingIdAndStudentId(bookingId, student.getId())).thenReturn(true);

        assertThat(detector.duplicateInBooking(bookingId, schoolId, row("S001")))
                .get()
                .extracting("code")
                .isEqualTo(RosterErrorCode.ROSTER_DUPLICATE_STUDENT);
    }

    private RosterRow row(String studentCode) {
        return new RosterRow(2, "Student", studentCode, "", LocalDate.of(2015, 1, 1),
                "", "", "0901234567", "6A1", "");
    }
}
