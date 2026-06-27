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
 * @param createdClasses number of classes created by the import
 * @param classSummary   PII-free per-class counters
 * @param errors         PII-free row errors
 */
public record RosterImportResponse(
        UUID importBatchId,
        RosterImportStatus status,
        int totalRows,
        int successCount,
        int failedCount,
        int createdClasses,
        List<ClassImportSummary> classSummary,
        List<RosterRowError> errors) {
}
