package com.ventourkids.features.roster.event;

import com.ventourkids.features.roster.entity.RosterImportStatus;

import java.util.UUID;

/**
 * PII-free application event emitted after a roster import completes.
 *
 * @param batchId     import batch identifier
 * @param bookingId   booking identifier
 * @param schoolId    school identifier
 * @param status      final import status
 * @param totalRows   total row count
 * @param successRows success row count
 * @param failedRows  failed row count
 */
public record RosterImportedEvent(
        UUID batchId,
        UUID bookingId,
        UUID schoolId,
        RosterImportStatus status,
        int totalRows,
        int successRows,
        int failedRows) {
}
