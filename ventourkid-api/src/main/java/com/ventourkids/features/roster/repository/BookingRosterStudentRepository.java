package com.ventourkids.features.roster.repository;

import com.ventourkids.features.roster.entity.BookingRosterStudent;
import com.ventourkids.features.roster.entity.RosterStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persists the students attached to a booking roster.
 */
public interface BookingRosterStudentRepository extends JpaRepository<BookingRosterStudent, UUID> {
    boolean existsByBooking_IdAndRosterIdentityHashAndRosterStatus(
            UUID bookingId, String rosterIdentityHash, RosterStatus rosterStatus);

    boolean existsByBooking_IdAndStudentCodeHashAndRosterStatus(
            UUID bookingId, String studentCodeHash, RosterStatus rosterStatus);

    List<BookingRosterStudent> findByRetentionExpiresAtBeforeAndAnonymizedAtIsNullAndRosterStatus(
            Instant cutoff, RosterStatus rosterStatus);
}
