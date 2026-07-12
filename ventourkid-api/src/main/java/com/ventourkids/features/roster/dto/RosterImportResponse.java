package com.ventourkids.features.roster.dto;

import com.ventourkids.features.roster.entity.RosterImportStatus;

import java.util.List;
import java.util.UUID;

/**
 * Result returned by a roster import request.
 *
 * @param importBatchId  import batch identifier
 * @param status         final import status
 * @param totalRows      number of parsed data rows
 * @param successCount   number of persisted rows
 * @param failedCount    number of rejected rows
 * @param insertedCount  number of newly inserted rows
 * @param updatedCount   number of existing rows updated in UPDATE_EXISTING mode
 * @param skippedCount   number of existing rows accepted without changes in SKIP_EXISTING mode
 * @param classSummary   PII-free per-class counters
 * @param errors         PII-free row errors
 * @param missingHeaders missing required template headers, if the file template is invalid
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
        List<ClassImportSummary> classSummary,
        List<RosterRowError> errors,
        List<String> missingHeaders) {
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
