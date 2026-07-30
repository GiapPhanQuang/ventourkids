package com.ventourkids.features.roster.dto;

import com.ventourkids.features.roster.entity.RosterImportStatus;

import java.util.List;
import java.util.UUID;

/**
 * Result returned by a roster import request.
 */
public record RosterImportResponse(
        UUID importBatchId,
        RosterImportStatus status,
        int totalRows,
        int successCount,
        int failedCount,
        int insertedCount,
        int updatedCount,
        int skippedCount,
        int accompanyingTotalRows,
        int accompanyingSuccessCount,
        int accompanyingFailedCount,
        int accompanyingInsertedCount,
        int accompanyingUpdatedCount,
        int accompanyingSkippedCount,
        int vehiclesCreated,
        int vehicleAssignmentsApplied,
        List<ClassImportSummary> classSummary,
        List<RoleImportSummary> roleSummary,
        List<RosterRowError> errors,
        List<String> missingHeaders,
        List<String> vehicleLabelWarnings,
        List<String> softFieldWarnings) {

    public RosterImportResponse {
        classSummary = classSummary == null ? List.of() : List.copyOf(classSummary);
        roleSummary = roleSummary == null ? List.of() : List.copyOf(roleSummary);
        errors = errors == null ? List.of() : List.copyOf(errors);
        missingHeaders = missingHeaders == null ? List.of() : List.copyOf(missingHeaders);
        vehicleLabelWarnings = vehicleLabelWarnings == null ? List.of() : List.copyOf(vehicleLabelWarnings);
        softFieldWarnings = softFieldWarnings == null ? List.of() : List.copyOf(softFieldWarnings);
    }

    public RosterImportResponse(UUID importBatchId,
                                RosterImportStatus status,
                                int totalRows,
                                int successCount,
                                int failedCount,
                                int insertedCount,
                                int updatedCount,
                                int skippedCount,
                                int accompanyingTotalRows,
                                int accompanyingSuccessCount,
                                int accompanyingFailedCount,
                                int accompanyingInsertedCount,
                                int accompanyingUpdatedCount,
                                int accompanyingSkippedCount,
                                List<ClassImportSummary> classSummary,
                                List<RoleImportSummary> roleSummary,
                                List<RosterRowError> errors,
                                List<String> missingHeaders) {
        this(importBatchId, status, totalRows, successCount, failedCount, insertedCount, updatedCount, skippedCount,
                accompanyingTotalRows, accompanyingSuccessCount, accompanyingFailedCount, accompanyingInsertedCount,
                accompanyingUpdatedCount, accompanyingSkippedCount, 0, 0, classSummary, roleSummary, errors,
                missingHeaders, List.of(), List.of());
    }

    public RosterImportResponse(UUID importBatchId,
                                RosterImportStatus status,
                                int totalRows,
                                int successCount,
                                int failedCount,
                                int insertedCount,
                                int updatedCount,
                                int skippedCount,
                                List<ClassImportSummary> classSummary,
                                List<RosterRowError> errors,
                                List<String> missingHeaders) {
        this(importBatchId, status, totalRows, successCount, failedCount, insertedCount, updatedCount, skippedCount,
                0, 0, 0, 0, 0, 0, classSummary, List.of(), errors, missingHeaders);
    }

    public RosterImportResponse(UUID importBatchId,
                                RosterImportStatus status,
                                int totalRows,
                                int successCount,
                                int failedCount,
                                int insertedCount,
                                int updatedCount,
                                int skippedCount,
                                List<ClassImportSummary> classSummary,
                                List<RosterRowError> errors) {
        this(importBatchId, status, totalRows, successCount, failedCount, insertedCount, updatedCount, skippedCount,
                classSummary, errors, List.of());
    }

    public RosterImportResponse(UUID importBatchId,
                                RosterImportStatus status,
                                int totalRows,
                                int successCount,
                                int failedCount,
                                List<ClassImportSummary> classSummary,
                                List<RosterRowError> errors) {
        this(importBatchId, status, totalRows, successCount, failedCount, successCount, 0, 0, classSummary, errors,
                List.of());
    }
}
