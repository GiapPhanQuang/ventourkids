package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.entity.StudentClassMembership;
import com.ventourkids.features.roster.repository.StudentClassMembershipRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudentClassMembershipServiceTest {
    private final StudentClassMembershipRepository repository = mock(StudentClassMembershipRepository.class);
    private final StudentClassMembershipService service = new StudentClassMembershipService(repository);

    @Test
    void createsMembershipWhenMissing() {
        UUID schoolId = UUID.randomUUID();
        Student student = student(schoolId);
        SchoolClass schoolClass = new SchoolClass(schoolId, "2026-2027", "6A1", "6A1");
        when(repository.findByStudentIdAndAcademicYear(any(), any())).thenReturn(Optional.empty());
        when(repository.findByStudentIdAndClassIdAndAcademicYear(any(), any(), any())).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        StudentClassMembershipService.MembershipResult result =
                service.createOrReuse(schoolId, "2026-2027", student, schoolClass, row());

        assertThat(result.createdMembership()).isTrue();
        assertThat(result.hasError()).isFalse();
    }

    @Test
    void rejectsExistingStudentClassConflict() {
        UUID schoolId = UUID.randomUUID();
        Student student = student(schoolId);
        SchoolClass incomingClass = new SchoolClass(schoolId, "2026-2027", "6A2", "6A2");
        StudentClassMembership existing = new StudentClassMembership(
                schoolId, student, new SchoolClass(schoolId, "2026-2027", "6A1", "6a1"), "2026-2027");
        when(repository.findByStudentIdAndAcademicYear(student.getId(), "2026-2027")).thenReturn(Optional.of(existing));

        StudentClassMembershipService.MembershipResult result =
                service.createOrReuse(schoolId, "2026-2027", student, incomingClass, row());

        assertThat(result.hasError()).isTrue();
        assertThat(result.error().code()).isEqualTo(RosterErrorCode.ROSTER_STUDENT_CLASS_CONFLICT);
    }

    private Student student(UUID schoolId) {
        return new Student(schoolId, "S001", "Student", LocalDate.of(2015, 1, 1),
                null, null, "0901234567", "hash");
    }

    private RosterRow row() {
        return new RosterRow(2, "Student", "S001", "", LocalDate.of(2015, 1, 1),
                "", "", "0901234567", "6A1", "");
    }
}
