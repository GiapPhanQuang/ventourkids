package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.dto.RosterRow;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import com.ventourkids.management.operationplan.entity.OperationPlan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class BookingRosterServiceTest {
    @Mock
    private BookingRosterStudentRepository bookingRosterStudentRepository;

    @InjectMocks
    private BookingRosterService bookingRosterService;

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

        bookingRosterService.createRows(List.of(new BookingRosterService.BookingRosterRow(
                operationPlan, schoolId, importBatch, row, "6a1", "code-hash", "identity-hash", "phone-hash",
                retention)));

        ArgumentCaptor<List<BookingRosterStudent>> captor = ArgumentCaptor.forClass(List.class);
        verify(bookingRosterStudentRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(1);
        BookingRosterStudent saved = captor.getValue().get(0);
        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getOperationPlanId()).isEqualTo(operationPlan.getId());
        assertThat(saved.getBookingId()).isEqualTo(booking.getId());
        assertThat(saved.getSchoolId()).isEqualTo(schoolId);
        assertThat(saved.getNormalizedClassName()).isEqualTo("6a1");
        assertThat(saved.getParentPhoneHash()).isEqualTo("phone-hash");
    }
}
