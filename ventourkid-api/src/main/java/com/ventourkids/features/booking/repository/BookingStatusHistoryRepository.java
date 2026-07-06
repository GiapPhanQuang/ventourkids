package com.ventourkids.features.booking.repository;

import com.ventourkids.features.booking.entity.BookingStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingStatusHistoryRepository extends JpaRepository<BookingStatusHistory, UUID> {
    List<BookingStatusHistory> findByBooking_IdOrderByOccurredAtAsc(UUID bookingId);
}
