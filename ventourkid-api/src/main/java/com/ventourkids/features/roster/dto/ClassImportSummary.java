package com.ventourkids.features.roster.dto;

/**
 * Per-class counters returned after a roster import.
 *
 * @param className    class display name
 * @param normalizedClassName normalized class lookup key
 * @param studentCount number of successfully imported rows for the class
 */
public record ClassImportSummary(String className, String normalizedClassName, int studentCount) {
    /**
     * Returns a copy with the student counter incremented by one.
     *
     * @return updated class summary
     */
    public ClassImportSummary incrementStudentCount() {
        return new ClassImportSummary(className, normalizedClassName, studentCount + 1);
    }
}
