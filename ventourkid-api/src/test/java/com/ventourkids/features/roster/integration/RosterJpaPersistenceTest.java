package com.ventourkids.features.roster.integration;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.entity.StudentClassMembership;
import com.ventourkids.features.roster.repository.BookingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.RosterImportBatchRepository;
import com.ventourkids.features.roster.repository.SchoolClassRepository;
import com.ventourkids.features.roster.repository.StudentClassMembershipRepository;
import com.ventourkids.features.roster.repository.StudentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class RosterJpaPersistenceTest {
    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private SchoolClassRepository schoolClassRepository;

    @Autowired
    private StudentClassMembershipRepository membershipRepository;

    @Autowired
    private RosterImportBatchRepository batchRepository;

    @Autowired
    private BookingRosterStudentRepository rosterStudentRepository;

    @Test
    void persistsRosterRelationshipGraphAndKeepsMasterDataWhenRosterRowDeleted() {
        UUID schoolId = UUID.randomUUID();
        String academicYear = "2026-2027";
        Booking booking = bookingRepository.save(new Booking(UUID.randomUUID(), schoolId, academicYear));
        SchoolClass schoolClass = schoolClassRepository.save(new SchoolClass(schoolId, academicYear, "6A1", "6a1"));
        Student student = studentRepository.save(new Student(schoolId, "S001", "Student One",
                LocalDate.of(2015, 1, 1), null, null, null, "identity-hash"));
        StudentClassMembership membership = membershipRepository.save(new StudentClassMembership(
                schoolId, student, schoolClass, academicYear));
        RosterImportBatch batch = batchRepository.save(new RosterImportBatch(
                booking, schoolId, UUID.randomUUID(), "roster.csv", "file-hash"));
        BookingRosterStudent rosterStudent = rosterStudentRepository.save(new BookingRosterStudent(
                booking, student, schoolClass, batch, 2, null));

        assertThat(rosterStudentRepository.existsByBookingIdAndStudentId(booking.getId(), student.getId())).isTrue();
        assertThat(membership.getId()).isNotNull();

        rosterStudentRepository.delete(rosterStudent);
        rosterStudentRepository.flush();

        assertThat(studentRepository.existsById(student.getId())).isTrue();
        assertThat(schoolClassRepository.existsById(schoolClass.getId())).isTrue();
        assertThat(batchRepository.existsById(batch.getId())).isTrue();
    }
}
