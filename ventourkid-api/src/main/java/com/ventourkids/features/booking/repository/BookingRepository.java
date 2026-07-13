package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.Booking;
import com.ventourkids.features.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    List<Booking> findBySchoolRepresentativeProfileId(UUID schoolRepresentativeProfileId);

    /**
     * Seat+snapshot: booking của một TRƯỜNG (mọi seat) — OR profileId để không rớt booking cũ
     * chưa backfill school_id (V32 reference).
     */
    List<Booking> findBySchoolIdOrSchoolRepresentativeProfileId(UUID schoolId, UUID schoolRepresentativeProfileId);

    // Thống kê dashboard phía trường (từ origin/dev — roster/school workstream).
    long countBySchoolRepresentativeProfileId(UUID schoolRepresentativeProfileId);

    @Query("SELECT b.status, COUNT(b) FROM Booking b WHERE b.schoolRepresentativeProfileId = :profileId GROUP BY b.status")
    List<Object[]> countByStatusForSchoolRepresentativeProfile(@Param("profileId") UUID profileId);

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
