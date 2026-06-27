package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.dto.RosterErrorCode;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.dto.RosterRowError;
import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.entity.StudentClassMembership;
import com.ventourkids.features.roster.repository.StudentClassMembershipRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/**
 * Creates or reuses student-class memberships and rejects class conflicts.
 */
@Service
public class StudentClassMembershipService {
    private final StudentClassMembershipRepository membershipRepository;

    /**
     * Creates a membership service.
     *
     * @param membershipRepository membership repository
     */
    public StudentClassMembershipService(StudentClassMembershipRepository membershipRepository) {
        this.membershipRepository = membershipRepository;
    }

    /**
     * Finds or creates a membership for a student and class.
     *
     * @param schoolId     school identifier
     * @param academicYear academic year label
     * @param student      student
     * @param schoolClass  class
     * @param row          import row
     * @return membership result, or conflict error
     */
    public MembershipResult createOrReuse(UUID schoolId, String academicYear, Student student, SchoolClass schoolClass,
                                          RosterRow row) {
        Optional<StudentClassMembership> byYear =
                membershipRepository.findByStudentIdAndAcademicYear(student.getId(), academicYear);
        if (byYear.isPresent() && !byYear.get().getClassId().equals(schoolClass.getId())) {
            return MembershipResult.conflict(new RosterRowError(row.rowNumber(), "className",
                    RosterErrorCode.ROSTER_STUDENT_CLASS_CONFLICT, "Student already belongs to another class"));
        }
        Optional<StudentClassMembership> exact = membershipRepository.findByStudentIdAndClassIdAndAcademicYear(
                student.getId(), schoolClass.getId(), academicYear);
        if (exact.isPresent()) {
            return MembershipResult.success(exact.get(), false);
        }
        return MembershipResult.success(membershipRepository.save(new StudentClassMembership(
                schoolId, student, schoolClass, academicYear)), true);
    }

    /**
     * Result of membership creation or conflict validation.
     *
     * @param membership        saved or existing membership
     * @param createdMembership true when created during this import
     * @param error             conflict error when present
     */
    public record MembershipResult(
            StudentClassMembership membership,
            boolean createdMembership,
            RosterRowError error) {
        /**
         * Creates a successful membership result.
         *
         * @param membership        membership
         * @param createdMembership true when newly created
         * @return successful result
         */
        public static MembershipResult success(StudentClassMembership membership, boolean createdMembership) {
            return new MembershipResult(membership, createdMembership, null);
        }

        /**
         * Creates a conflict result.
         *
         * @param error row error
         * @return conflict result
         */
        public static MembershipResult conflict(RosterRowError error) {
            return new MembershipResult(null, false, error);
        }

        /**
         * Indicates whether this result is a conflict.
         *
         * @return true when conflict
         */
        public boolean hasError() {
            return error != null;
        }
    }
}
