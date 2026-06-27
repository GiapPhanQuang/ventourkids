package com.ventourkids.features.roster.dto;

import java.util.UUID;

/**
 * Per-class counters returned after a roster import.
 *
 * @param classId      class identifier
 * @param className    class display name
 * @param normalizedClassName normalized class lookup key
 * @param createdClass true when the class was created during this import
 * @param studentCount number of successfully imported rows for the class
 */
public record ClassImportSummary(UUID classId, String className, String normalizedClassName, int studentCount,
                                 boolean createdClass) {
    /**
     * Returns a copy with the student counter incremented by one.
     *
     * @return updated class summary
     */
    public ClassImportSummary incrementStudentCount() {
        return new ClassImportSummary(classId, className, normalizedClassName, studentCount + 1, createdClass);
    }
}
