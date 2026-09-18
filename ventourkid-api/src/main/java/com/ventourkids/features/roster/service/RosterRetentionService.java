package com.ventourkids.features.roster.service;

import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterAccompanying;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterAuditAction;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.entity.RosterStudentMedical;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.RosterImportBatchRepository;
import com.ventourkids.features.roster.repository.RosterStudentMedicalRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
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
    private final RosterStudentMedicalRepository medicalRepository;

    public RosterRetentionService(BookingRosterStudentRepository rosterStudentRepository,
                                  BookingRosterAccompanyingRepository accompanyingRepository,
                                  RosterImportBatchRepository batchRepository,
                                  RosterAuditService auditService,
                                  RosterStudentMedicalRepository medicalRepository) {
        this.rosterStudentRepository = rosterStudentRepository;
        this.accompanyingRepository = accompanyingRepository;
        this.batchRepository = batchRepository;
        this.auditService = auditService;
        this.medicalRepository = medicalRepository;
    }

    @Transactional
    public int anonymizeExpiredRosters(Instant now) {
        List<BookingRosterStudent> expiredStudents = new ArrayList<>();
        expiredStudents.addAll(rosterStudentRepository
                .findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(now, RosterStatus.ACTIVE));
        expiredStudents.addAll(rosterStudentRepository
                .findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(now, RosterStatus.DELETED));
        List<UUID> studentIds = expiredStudents.stream().map(BookingRosterStudent::getId).toList();
        if (!studentIds.isEmpty()) {
            medicalRepository.findByRosterStudentIdIn(studentIds).forEach(RosterStudentMedical::anonymize);
            medicalRepository.saveAll(medicalRepository.findByRosterStudentIdIn(studentIds));
        }
        expiredStudents.forEach(row -> row.anonymize(now));
        rosterStudentRepository.saveAll(expiredStudents);

        List<BookingRosterAccompanying> expiredAdults = new ArrayList<>();
        expiredAdults.addAll(accompanyingRepository
                .findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
                        now, AccompanyingRosterStatus.ACTIVE));
        expiredAdults.addAll(accompanyingRepository
                .findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
                        now, AccompanyingRosterStatus.DELETED));
        expiredAdults.forEach(row -> row.anonymize(now));
        accompanyingRepository.saveAll(expiredAdults);

        Map<UUID, Long> rowsByBatchId = new HashMap<>();
        expiredStudents.stream()
                .filter(row -> row.getImportBatch() != null)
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

    /**
     * Dev/manual: anonymize all non-anonymized roster rows for one operation plan
     * (ACTIVE + soft-DELETED; ignores retention_expires_at).
     */
    @Transactional
    public int anonymizeForOperationPlan(UUID operationPlanId, Instant now) {
        List<BookingRosterStudent> students = rosterStudentRepository
                .findByOperationPlan_Id(operationPlanId)
                .stream()
                .filter(row -> row.getRosterStatus() != RosterStatus.ANONYMIZED)
                .toList();
        List<UUID> studentIds = students.stream().map(BookingRosterStudent::getId).toList();
        if (!studentIds.isEmpty()) {
            medicalRepository.findByRosterStudentIdIn(studentIds).forEach(RosterStudentMedical::anonymize);
            medicalRepository.saveAll(medicalRepository.findByRosterStudentIdIn(studentIds));
        }
        students.forEach(row -> row.anonymize(now));
        rosterStudentRepository.saveAll(students);

        List<BookingRosterAccompanying> adults = accompanyingRepository
                .findByOperationPlan_Id(operationPlanId)
                .stream()
                .filter(row -> row.getRosterStatus() != AccompanyingRosterStatus.ANONYMIZED)
                .toList();
        adults.forEach(row -> row.anonymize(now));
        accompanyingRepository.saveAll(adults);
        return students.size() + adults.size();
    }
}
