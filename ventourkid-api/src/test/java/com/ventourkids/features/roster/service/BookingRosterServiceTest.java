package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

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
    void createLink_Success() {
        Booking booking = new Booking(UUID.randomUUID(), UUID.randomUUID(), "2026-2027");
        Student student = new Student(UUID.randomUUID(), "ST123", "John Doe", null, "M", "Jane Doe", "0901234567", "hash");
        SchoolClass schoolClass = new SchoolClass(UUID.randomUUID(), "2026-2027", "6A1", "6a1");
        RosterImportBatch importBatch = new RosterImportBatch(booking, UUID.randomUUID(), UUID.randomUUID(), "test.xlsx", "hash");
        int rowNumber = 2;

        bookingRosterService.createLink(booking, student, schoolClass, importBatch, rowNumber);

        ArgumentCaptor<BookingRosterStudent> captor = ArgumentCaptor.forClass(BookingRosterStudent.class);
        verify(bookingRosterStudentRepository).save(captor.capture());

        BookingRosterStudent saved = captor.getValue();
        assertThat(saved).isNotNull();
        // Since fields are private and we don't have getters for all, we check id generation
        assertThat(saved.getId()).isNotNull();
    }
}
