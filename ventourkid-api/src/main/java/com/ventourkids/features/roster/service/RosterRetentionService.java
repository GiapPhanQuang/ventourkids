package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterAuditAction;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.RosterImportBatchRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Applies privacy retention to booking roster PII.
 */
@Service
public class RosterRetentionService {
    private final BookingRosterStudentRepository rosterStudentRepository;
    private final RosterImportBatchRepository batchRepository;
    private final RosterAuditService auditService;

    public RosterRetentionService(BookingRosterStudentRepository rosterStudentRepository,
                                  RosterImportBatchRepository batchRepository,
                                  RosterAuditService auditService) {
        this.rosterStudentRepository = rosterStudentRepository;
        this.batchRepository = batchRepository;
        this.auditService = auditService;
    }

    @Transactional
    public int anonymizeExpiredRosters(Instant now) {
        List<BookingRosterStudent> expiredRows =
                rosterStudentRepository.findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
                        now, RosterStatus.ACTIVE);
        expiredRows.forEach(row -> row.anonymize(now));
        rosterStudentRepository.saveAll(expiredRows);
        Map<UUID, Long> rowsByBatchId = expiredRows.stream()
                .collect(Collectors.groupingBy(row -> row.getImportBatch().getId(), Collectors.counting()));

        List<RosterImportBatch> expiredBatches =
                batchRepository.findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndStatusNot(
                        now, RosterImportStatus.ANONYMIZED);
        expiredBatches.forEach(batch -> {
            batch.anonymize(now);
            auditService.recordRetention(batch, rowsByBatchId.getOrDefault(batch.getId(), 0L).intValue(),
                    RosterAuditAction.ROSTER_ANONYMIZED);
        });
        batchRepository.saveAll(expiredBatches);
        return expiredRows.size();
    }
}
