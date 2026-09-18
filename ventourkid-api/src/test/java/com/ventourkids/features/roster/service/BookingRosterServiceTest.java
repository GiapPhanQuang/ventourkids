package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.repository.BookingRosterJdbcRepository;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingRosterServiceTest {
    private static final String TEST_KEY = Base64.getEncoder().encodeToString(new byte[16]);

    @Mock
    private BookingRosterStudentRepository bookingRosterStudentRepository;

    @Mock
    private BookingRosterJdbcRepository rosterJdbcRepository;

    @InjectMocks
    private BookingRosterService bookingRosterService;

    private String previousKey;

    @BeforeEach
    void setEncryptionKey() {
        previousKey = System.getProperty("roster.encryption.key");
        System.setProperty("roster.encryption.key", TEST_KEY);
    }

    @AfterEach
    void restoreEncryptionKey() {
        if (previousKey == null) {
            System.clearProperty("roster.encryption.key");
        } else {
            System.setProperty("roster.encryption.key", previousKey);
        }
    }

    @Test
    void createRowsPersistsOperationPlanScopedRosterRows() {
        Booking booking = new Booking(UUID.randomUUID(), UUID.randomUUID(), "2026-2027");
        OperationPlan operationPlan = new OperationPlan();
        operationPlan.setId(UUID.randomUUID());
        operationPlan.setBookingId(booking.getId());
        operationPlan.setBookingVersionId(UUID.randomUUID());
        UUID schoolId = UUID.randomUUID();
        Instant retention = Instant.now().plusSeconds(86400);
        RosterImportBatch importBatch = new RosterImportBatch(
                booking, schoolId, UUID.randomUUID(), "test.xlsx", "hash", retention);
        RosterRow row = new RosterRow(2, "John Doe", "ST123", "", LocalDate.of(2015, 1, 1),
                "M", "Jane Doe", "0901234567", "6A1", "Needs support");

        when(rosterJdbcRepository.batchInsertRosterRows(anyList())).thenReturn(List.of(UUID.randomUUID()));

        bookingRosterService.createRows(List.of(new BookingRosterService.BookingRosterRow(
                operationPlan, schoolId, importBatch, row, "6a1", "code-hash", "identity-hash", "phone-hash",
                retention)));

        verify(rosterJdbcRepository).batchInsertRosterRows(anyList());
    }

    @Test
    void markActiveRowsDeletedUsesBulkUpdate() {
        UUID operationPlanId = UUID.randomUUID();
        Instant deletedAt = Instant.now();

        bookingRosterService.markActiveRowsDeleted(operationPlanId, deletedAt);

        verify(bookingRosterStudentRepository).markRowsDeletedByOperationPlanId(
                operationPlanId,
                com.ventourkids.features.roster.entity.RosterStatus.ACTIVE,
                com.ventourkids.features.roster.entity.RosterStatus.DELETED,
                deletedAt);
    }
}
