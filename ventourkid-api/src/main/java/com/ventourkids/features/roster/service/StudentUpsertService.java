package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.repository.StudentRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/**
 * Creates or reuses master student records from roster rows.
 */
@Service
public class StudentUpsertService {
    private final StudentIdentityService identityService;
    private final StudentRepository studentRepository;

    /**
     * Creates a student upsert service.
     *
     * @param identityService   identity hash service
     * @param studentRepository student repository
     */
    public StudentUpsertService(StudentIdentityService identityService, StudentRepository studentRepository) {
        this.identityService = identityService;
        this.studentRepository = studentRepository;
    }

    /**
     * Creates or reuses a student by code or fallback identity hash.
     *
     * @param schoolId school identifier
     * @param row      parsed row
     * @return persisted student
     */
    public Student upsert(UUID schoolId, RosterRow row) {
        String identityHash = identityService.identityHash(schoolId, row);
        Optional<Student> existing = Optional.empty();
        if (row.studentCode() != null && !row.studentCode().isBlank()) {
            existing = studentRepository.findBySchoolIdAndStudentCode(schoolId, row.studentCode().trim());
        }
        existing = existing.or(() -> studentRepository.findBySchoolIdAndIdentityHash(schoolId, identityHash));
        if (existing.isPresent()) {
            Student student = existing.get();
            student.refreshDetails(row.fullName().trim(), blankToNull(row.gender()), blankToNull(row.parentName()),
                    blankToNull(row.parentPhone()));
            return studentRepository.save(student);
        }
        return studentRepository.save(new Student(
                schoolId,
                blankToNull(row.studentCode()),
                row.fullName().trim(),
                row.dateOfBirth(),
                blankToNull(row.gender()),
                blankToNull(row.parentName()),
                blankToNull(row.parentPhone()),
                identityHash));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
