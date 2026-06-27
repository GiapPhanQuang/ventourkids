package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.repository.StudentRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudentUpsertServiceTest {
    private final StudentRepository repository = mock(StudentRepository.class);
    private final StudentUpsertService service = new StudentUpsertService(new StudentIdentityService(), repository);

    @Test
    void createsStudentWhenNoExistingRecordMatches() {
        when(repository.findBySchoolIdAndStudentCode(any(), any())).thenReturn(Optional.empty());
        when(repository.findBySchoolIdAndIdentityHash(any(), any())).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Student student = service.upsert(UUID.randomUUID(), row("S001"));

        assertThat(student.getStudentCode()).isEqualTo("S001");
        assertThat(student.getIdentityHash()).isNotBlank();
    }

    @Test
    void reusesStudentByStudentCode() {
        UUID schoolId = UUID.randomUUID();
        Student existing = new Student(schoolId, "S001", "Student", LocalDate.of(2015, 1, 1),
                null, null, "0901234567", "hash");
        when(repository.findBySchoolIdAndStudentCode(schoolId, "S001")).thenReturn(Optional.of(existing));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Student student = service.upsert(schoolId, row("S001"));

        assertThat(student).isSameAs(existing);
    }

    private RosterRow row(String studentCode) {
        return new RosterRow(2, "Student", studentCode, "", LocalDate.of(2015, 1, 1),
                "", "", "0901234567", "6A1", "");
    }
}
