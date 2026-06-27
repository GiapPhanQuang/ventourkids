package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.SchoolClass;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Provides lookup and persistence operations for school classes.
 */
public interface SchoolClassRepository extends JpaRepository<SchoolClass, UUID> {
    /**
     * Finds a class by the normalized per-school import key.
     *
     * @param schoolId            school identifier
     * @param academicYear        academic year label
     * @param normalizedClassName normalized class name
     * @return matching class when present
     */
    Optional<SchoolClass> findBySchoolIdAndAcademicYearAndNormalizedClassName(
            UUID schoolId, String academicYear, String normalizedClassName);
}
