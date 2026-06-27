package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.repository.SchoolClassRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Finds or creates school classes during roster import.
 */
@Service
public class SchoolClassService {
    private final ClassNameNormalizer classNameNormalizer;
    private final SchoolClassRepository schoolClassRepository;

    /**
     * Creates a school class service.
     *
     * @param classNameNormalizer  class name normalizer
     * @param schoolClassRepository class repository
     */
    public SchoolClassService(ClassNameNormalizer classNameNormalizer, SchoolClassRepository schoolClassRepository) {
        this.classNameNormalizer = classNameNormalizer;
        this.schoolClassRepository = schoolClassRepository;
    }

    /**
     * Finds or creates a class for a school and academic year.
     *
     * @param schoolId     school identifier
     * @param academicYear academic year label
     * @param className    display class name
     * @return class lookup result
     */
    public SchoolClassResult findOrCreateClass(UUID schoolId, String academicYear, String className) {
        String normalized = classNameNormalizer.normalize(className);
        return schoolClassRepository.findBySchoolIdAndAcademicYearAndNormalizedClassName(schoolId, academicYear, normalized)
                .map(existing -> new SchoolClassResult(existing, false))
                .orElseGet(() -> new SchoolClassResult(
                        schoolClassRepository.save(new SchoolClass(schoolId, academicYear, className.trim(), normalized)), true));
    }

    /**
     * Saves a class after its counters have changed.
     *
     * @param schoolClass class to save
     * @return saved class
     */
    public SchoolClass save(SchoolClass schoolClass) {
        return schoolClassRepository.save(schoolClass);
    }

    /**
     * Result of a class lookup.
     *
     * @param schoolClass  found or created class
     * @param createdClass true when created during this lookup
     */
    public record SchoolClassResult(SchoolClass schoolClass, boolean createdClass) {
    }
}
