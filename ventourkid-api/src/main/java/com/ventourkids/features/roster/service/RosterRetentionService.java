package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterAuditAction;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.RosterImportBatchRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Applies privacy retention to booking roster PII (students + accompanying adults).
 */
@Service
public class RosterRetentionService {
    private final BookingRosterStudentRepository rosterStudentRepository;
    private final BookingRosterAccompanyingRepository accompanyingRepository;
    private final RosterImportBatchRepository batchRepository;
    private final RosterAuditService auditService;

    public RosterRetentionService(BookingRosterStudentRepository rosterStudentRepository,
                                  BookingRosterAccompanyingRepository accompanyingRepository,
                                  RosterImportBatchRepository batchRepository,
                                  RosterAuditService auditService) {
        this.rosterStudentRepository = rosterStudentRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.batchRepository = batchRepository;
        this.auditService = auditService;
    }

    @Transactional
    public int anonymizeExpiredRosters(Instant now) {
        List<BookingRosterStudent> expiredStudents =
                rosterStudentRepository.findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
                        now, RosterStatus.ACTIVE);
        expiredStudents.forEach(row -> row.anonymize(now));
        rosterStudentRepository.saveAll(expiredStudents);

        List<BookingRosterAccompanying> expiredAdults =
                accompanyingRepository.findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
                        now, AccompanyingRosterStatus.ACTIVE);
        expiredAdults.forEach(row -> row.anonymize(now));
        accompanyingRepository.saveAll(expiredAdults);

        Map<UUID, Long> rowsByBatchId = new HashMap<>();
        expiredStudents.stream()
                .collect(Collectors.groupingBy(row -> row.getImportBatch().getId(), Collectors.counting()))
                .forEach((batchId, count) -> rowsByBatchId.merge(batchId, count, Long::sum));
        // importBatch có thể null (HDV nhập tay, không qua Excel — V55, 2026-07-24); bỏ qua nhóm
        // này khỏi việc dọn batch, vì không có batch thật nào để đối chiếu retention theo.
        expiredAdults.stream()
                .filter(row -> row.getImportBatch() != null)
                .collect(Collectors.groupingBy(row -> row.getImportBatch().getId(), Collectors.counting()))
                .forEach((batchId, count) -> rowsByBatchId.merge(batchId, count, Long::sum));

        List<RosterImportBatch> expiredBatches =
                batchRepository.findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndStatusNot(
                        now, RosterImportStatus.ANONYMIZED);
        expiredBatches.forEach(batch -> {
            batch.anonymize(now);
            auditService.recordRetention(batch, rowsByBatchId.getOrDefault(batch.getId(), 0L).intValue(),
                    RosterAuditAction.ROSTER_ANONYMIZED);
        });
        batchRepository.saveAll(expiredBatches);
        return expiredStudents.size() + expiredAdults.size();
    }
}
