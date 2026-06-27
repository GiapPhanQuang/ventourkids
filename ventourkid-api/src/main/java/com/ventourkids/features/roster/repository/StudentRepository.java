package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Provides student master data lookup for roster imports.
 */
public interface StudentRepository extends JpaRepository<Student, UUID> {
    /**
     * Finds a student by school-specific student code.
     *
     * @param schoolId    school identifier
     * @param studentCode student code
     * @return matching student when present
     */
    Optional<Student> findBySchoolIdAndStudentCode(UUID schoolId, String studentCode);

    /**
     * Finds a student by fallback identity hash.
     *
     * @param schoolId     school identifier
     * @param identityHash normalized identity hash
     * @return matching student when present
     */
    Optional<Student> findBySchoolIdAndIdentityHash(UUID schoolId, String identityHash);
}
