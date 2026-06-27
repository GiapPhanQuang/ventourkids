package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.StudentClassMembership;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

/**
 * Provides lookup and persistence operations for student-class memberships.
 */
public interface StudentClassMembershipRepository extends JpaRepository<StudentClassMembership, UUID> {
    /**
     * Finds a student's membership for an academic year.
     *
     * @param studentId    student identifier
     * @param academicYear academic year label
     * @return membership when present
     */
    @Query("select m from StudentClassMembership m where m.student.id = :studentId and m.academicYear = :academicYear")
    Optional<StudentClassMembership> findByStudentIdAndAcademicYear(UUID studentId, String academicYear);

    /**
     * Finds an exact student-class membership for an academic year.
     *
     * @param studentId    student identifier
     * @param classId      class identifier
     * @param academicYear academic year label
     * @return matching membership when present
     */
    @Query("select m from StudentClassMembership m where m.student.id = :studentId and m.schoolClass.id = :classId and m.academicYear = :academicYear")
    Optional<StudentClassMembership> findByStudentIdAndClassIdAndAcademicYear(UUID studentId, UUID classId,
                                                                              String academicYear);
}
