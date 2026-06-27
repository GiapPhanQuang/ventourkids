package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.BookingRosterStudent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;

/**
 * Persists the students attached to a booking roster.
 */
public interface BookingRosterStudentRepository extends JpaRepository<BookingRosterStudent, UUID> {
    /**
     * Checks whether a student is already linked to a booking.
     *
     * @param bookingId booking identifier
     * @param studentId student identifier
     * @return true when the booking already contains the student
     */
    @Query("select count(r) > 0 from BookingRosterStudent r where r.booking.id = :bookingId and r.student.id = :studentId")
    boolean existsByBookingIdAndStudentId(UUID bookingId, UUID studentId);
}
