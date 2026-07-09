package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    List<Booking> findBySchoolRepresentativeProfileId(UUID schoolRepresentativeProfileId);

    /**
     * Sales Staff "queue" view: only the bookings this Sales Staff is assigned to. Bookings are
     * routed to a specific Sales Staff via round-robin at submission (see BookingServiceImpl),
     * so a Sales Staff never sees bookings owned by a colleague or an unassigned pool.
     */
    List<Booking> findBySalesStaffProfileId(UUID salesStaffProfileId);

    List<Booking> findByStatus(BookingStatus status);

    /** How many bookings already carry a Sales Staff assignment — the round-robin rotation counter. */
    long countBySalesStaffProfileIdNotNull();
}
