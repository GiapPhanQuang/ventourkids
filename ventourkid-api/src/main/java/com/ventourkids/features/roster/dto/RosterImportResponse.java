package com.ventourkids.features.roster.dto;

import com.ventourkids.features.roster.entity.RosterImportStatus;

import java.util.List;
import java.util.UUID;

/**
 * Result returned by a roster import request.
 *
 * @param importBatchId           import batch identifier
 * @param status                  final import status
 * @param totalRows               number of parsed data rows (students + accompanying)
 * @param successCount            number of accepted rows (insert + update + skip)
 * @param failedCount             number of rejected rows
 * @param insertedCount           newly inserted student rows
 * @param updatedCount            updated student rows
 * @param skippedCount            skipped student rows
 * @param accompanyingTotalRows   accompanying adult rows parsed
 * @param accompanyingSuccessCount accompanying adult rows accepted
 * @param accompanyingFailedCount accompanying adult rows rejected
 * @param accompanyingInsertedCount newly inserted accompanying rows
 * @param accompanyingUpdatedCount updated accompanying rows
 * @param accompanyingSkippedCount skipped accompanying rows
 * @param classSummary            PII-free per-class counters (students)
 * @param roleSummary             PII-free per-role counters (accompanying)
 * @param errors                  PII-free row errors
 * @param missingHeaders          missing required template headers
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
        List<ClassImportSummary> classSummary,
        List<RoleImportSummary> roleSummary,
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
