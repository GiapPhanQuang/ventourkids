package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.BookingVersion;
import com.ventourkids.features.booking.entity.BookingVersionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingVersionRepository extends JpaRepository<BookingVersion, UUID> {
    List<BookingVersion> findByBooking_IdOrderByVersionNoDesc(UUID bookingId);

    Optional<BookingVersion> findByBooking_IdAndStatus(UUID bookingId, BookingVersionStatus status);

    List<BookingVersion> findByStatusAndProposalValidUntilBefore(BookingVersionStatus status, LocalDate date);
}
