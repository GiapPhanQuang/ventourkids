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

    long countBySchoolRepresentativeProfileId(UUID schoolRepresentativeProfileId);

    @Query("SELECT b.status, COUNT(b) FROM Booking b WHERE b.schoolRepresentativeProfileId = :profileId GROUP BY b.status")
    List<Object[]> countByStatusForSchoolRepresentativeProfile(@Param("profileId") UUID profileId);

    List<Booking> findBySalesStaffProfileId(UUID salesStaffProfileId);

    List<Booking> findByStatus(BookingStatus status);

    /**
     * Sales Staff "queue" view: bookings already claimed by this Sales Staff, PLUS
     * unclaimed bookings (salesStaffProfileId still null) so there is a way to
     * discover and claim new PENDING requests. There is no assignment/routing rule
     * (round-robin, territory, etc.) — any Sales Staff may claim any unclaimed booking.
     */
    @Query("SELECT b FROM Booking b WHERE b.salesStaffProfileId = :salesStaffProfileId OR b.salesStaffProfileId IS NULL")
    List<Booking> findBySalesStaffProfileIdOrUnclaimed(@Param("salesStaffProfileId") UUID salesStaffProfileId);
}
