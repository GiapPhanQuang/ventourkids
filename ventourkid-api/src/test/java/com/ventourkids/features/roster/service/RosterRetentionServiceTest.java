package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.AccompanyingRosterStatus;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterAuditAction;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.RosterImportStatus;
import com.ventourkids.features.roster.entity.RosterStatus;
import com.ventourkids.features.roster.repository.BookingRosterAccompanyingRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.features.roster.repository.RosterImportBatchRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RosterRetentionServiceTest {
    private final BookingRosterStudentRepository rosterStudentRepository = mock(BookingRosterStudentRepository.class);
    private final BookingRosterAccompanyingRepository accompanyingRepository =
            mock(BookingRosterAccompanyingRepository.class);
    private final RosterImportBatchRepository batchRepository = mock(RosterImportBatchRepository.class);
    private final RosterAuditService auditService = mock(RosterAuditService.class);
    private final com.ventourkids.features.roster.repository.RosterStudentMedicalRepository medicalRepository =
            mock(com.ventourkids.features.roster.repository.RosterStudentMedicalRepository.class);
    private final RosterRetentionService service =
            new RosterRetentionService(rosterStudentRepository, accompanyingRepository, batchRepository, auditService,
                    medicalRepository);

    @Test
    void anonymizesExpiredActiveRosterRowsAndBatches() {
        Instant now = Instant.now();
        UUID schoolId = UUID.randomUUID();
        Booking booking = new Booking(UUID.randomUUID(), schoolId, "2026-2027");
        OperationPlan operationPlan = new OperationPlan();
        operationPlan.setId(UUID.randomUUID());
        operationPlan.setBookingId(booking.getId());
        operationPlan.setBookingVersionId(UUID.randomUUID());
        RosterImportBatch batch = new RosterImportBatch(
                booking, schoolId, UUID.randomUUID(), "file.csv", "hash", now.minusSeconds(1));
        BookingRosterStudent row = new BookingRosterStudent(
                operationPlan,
                schoolId,
                batch,
                2,
                "Student One",
                LocalDate.of(2015, 1, 1).toString(),
                "FEMALE",
                "code-hash",
                "identity-hash",
                "6A1",
                "6a1",
                "Parent",
                "0901234567",
                "notes",
                now.minusSeconds(1));

        when(rosterStudentRepository.findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
                now, RosterStatus.ACTIVE)).thenReturn(List.of(row));
        when(medicalRepository.findByRosterStudentIdIn(any())).thenReturn(List.of());
        when(accompanyingRepository.findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
                now, AccompanyingRosterStatus.ACTIVE)).thenReturn(List.of());
        when(batchRepository.findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndStatusNot(
                now, RosterImportStatus.ANONYMIZED)).thenReturn(List.of(batch));

        int count = service.anonymizeExpiredRosters(now);

        assertThat(count).isEqualTo(1);
        assertThat(row.getRosterStatus()).isEqualTo(RosterStatus.ANONYMIZED);
        assertThat(batch.getStatus()).isEqualTo(RosterImportStatus.ANONYMIZED);
        verify(rosterStudentRepository).saveAll(List.of(row));
        verify(accompanyingRepository).saveAll(List.of());
        verify(batchRepository).saveAll(List.of(batch));
        verify(auditService).recordRetention(batch, 1, RosterAuditAction.ROSTER_ANONYMIZED);
    }
}
