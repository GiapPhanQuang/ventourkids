package com.ventourkids.features.roster.service;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterImportBatch;
import com.ventourkids.features.roster.entity.SchoolClass;
import com.ventourkids.features.roster.entity.Student;
import com.ventourkids.features.roster.repository.BookingRosterStudentRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Creates booking roster links after student and class records are ready.
 */
@Service
public class BookingRosterService {
    private final BookingRosterStudentRepository bookingRosterStudentRepository;

    /**
     * Creates a booking roster service.
     *
     * @param bookingRosterStudentRepository booking roster repository
     */
    public BookingRosterService(BookingRosterStudentRepository bookingRosterStudentRepository) {
        this.bookingRosterStudentRepository = bookingRosterStudentRepository;
    }

    /**
     * Creates a booking roster link for a student.
     *
     * @param booking       booking
     * @param student       student
     * @param schoolClass   class
     * @param importBatch   import batch
     * @param rowNumber     original spreadsheet row number
     */
    public void createLink(Booking booking, Student student, SchoolClass schoolClass, RosterImportBatch importBatch,
                           int rowNumber) {
        bookingRosterStudentRepository.save(new BookingRosterStudent(
                booking, student, schoolClass, importBatch, rowNumber));
    }
}
