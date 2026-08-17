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

    /** Bookings this Sales Staff already owns (claimed or created offline). */
    List<Booking> findBySalesStaffProfileId(UUID salesStaffProfileId);

    /** Shared request queue: school-submitted bookings nobody has claimed yet. */
    List<Booking> findBySalesStaffProfileIdIsNullAndStatus(BookingStatus status);

    List<Booking> findByStatus(BookingStatus status);
}
